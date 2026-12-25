package mx.rutaluvianos.catalogo.soporte;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * Fabrica tokens como los de `identidad` (RS256 con {@code kid}, emisor, {@code sub}, {@code sid}, {@code est}
 * y {@code rol}) y también los malos de los casos de abuso. Las claves se generan al vuelo en cada JVM:
 * no hay ninguna clave en el repositorio.
 */
public final class TokensDePrueba {

    public static final String EMISOR = "rutaluvianos-identidad";

    private TokensDePrueba() {
    }

    /** Un par RSA con su {@code kid} (la huella RFC 7638, como en `identidad`). */
    public record Par(String kid, KeyPair claves) {

        public RSAKey publica() {
            return build(false);
        }

        private RSAKey build(boolean conPrivada) {
            try {
                RSAKey.Builder b = new RSAKey.Builder((RSAPublicKey) claves.getPublic()).keyID(kid);
                if (conPrivada) {
                    b.privateKey((RSAPrivateKey) claves.getPrivate());
                }
                return b.build();
            } catch (RuntimeException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public static Par nuevoPar() {
        return nuevoPar(2048);
    }

    public static Par nuevoPar(int bits) {
        try {
            KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
            generador.initialize(bits);
            KeyPair claves = generador.generateKeyPair();
            String kid = new RSAKey.Builder((RSAPublicKey) claves.getPublic()).build().computeThumbprint().toString();
            return new Par(kid, claves);
        } catch (NoSuchAlgorithmException | JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Claims de un acceso normal; el consumidor los puede cambiar antes de firmar. */
    public static JWTClaimsSet.Builder claimsDeAcceso(UUID usuario, List<String> roles) {
        Instant ahora = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer(EMISOR)
                .subject(usuario.toString())
                .claim("sid", UUID.randomUUID().toString())
                .claim("est", "ACTIVO")
                .claim("rol", roles)
                .issueTime(Date.from(ahora))
                .expirationTime(Date.from(ahora.plusSeconds(900)));
    }

    public static final String AUDIENCIA_DE_SERVICIO = "catalogo";

    /** Claims de un token de SERVICIO como los que emitirá `identidad`: {@code tipo=servicio}, {@code sub} = el servicio, audiencia de catalogo. */
    public static JWTClaimsSet.Builder claimsDeServicio(String servicio) {
        Instant ahora = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer(EMISOR)
                .subject(servicio)
                .audience(AUDIENCIA_DE_SERVICIO)
                .claim("tipo", "servicio")
                .issueTime(Date.from(ahora))
                .expirationTime(Date.from(ahora.plusSeconds(300)));
    }

    /** Token de servicio válido de {@code servicio} (p. ej. {@code pedidos}). */
    public static String servicio(Par par, String servicio) {
        return firmar(par, claimsDeServicio(servicio).build());
    }

    /** Token de servicio al que la prueba le cambia algo antes de firmar (otra audiencia, vencido, sin {@code tipo}...). */
    public static String servicio(Par par, String servicio, Consumer<JWTClaimsSet.Builder> ajuste) {
        JWTClaimsSet.Builder claims = claimsDeServicio(servicio);
        ajuste.accept(claims);
        return firmar(par, claims.build());
    }

    /** Acceso válido de {@code usuario} con esos roles, firmado con {@code par}. */
    public static String acceso(Par par, UUID usuario, String... roles) {
        return firmar(par, claimsDeAcceso(usuario, List.of(roles)).build());
    }

    /** Acceso válido de un usuario cualquiera con esos roles. */
    public static String acceso(Par par, String... roles) {
        return acceso(par, UUID.randomUUID(), roles);
    }

    public static String firmar(Par par, Consumer<JWTClaimsSet.Builder> ajuste, UUID usuario, String... roles) {
        JWTClaimsSet.Builder claims = claimsDeAcceso(usuario, List.of(roles));
        ajuste.accept(claims);
        return firmar(par, claims.build());
    }

    public static String firmar(Par par, JWTClaimsSet claims) {
        return firmarConKid(par, par.kid(), claims);
    }

    /** Firma con la privada de {@code par} pero declara el {@code kid} que se pida (puede ser {@code null}). */
    public static String firmarConKid(Par par, String kid, JWTClaimsSet claims) {
        try {
            JWSHeader.Builder cabecera = new JWSHeader.Builder(JWSAlgorithm.RS256).type(com.nimbusds.jose.JOSEObjectType.JWT);
            if (kid != null) {
                cabecera.keyID(kid);
            }
            SignedJWT jwt = new SignedJWT(cabecera.build(), claims);
            jwt.sign(new RSASSASigner((RSAPrivateKey) par.claves().getPrivate()));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Firma RS256 a mano con la API de Java: Nimbus se niega a firmar con claves de menos de 2048 bits y esta
     * prueba necesita un token bien firmado con una clave débil para comprobar que el servicio la rechaza.
     */
    public static String firmarSinLimites(Par par, JWTClaimsSet claims) {
        try {
            String cabecera = "{\"alg\":\"RS256\",\"typ\":\"JWT\",\"kid\":\"%s\"}".formatted(par.kid());
            String firmando = "%s.%s".formatted(base64(cabecera), base64(claims.toString()));
            java.security.Signature firma = java.security.Signature.getInstance("SHA256withRSA");
            firma.initSign(par.claves().getPrivate());
            firma.update(firmando.getBytes(StandardCharsets.UTF_8));
            return "%s.%s".formatted(firmando, Base64.getUrlEncoder().withoutPadding().encodeToString(firma.sign()));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** HS256 con {@code secreto} (p. ej. los bytes de la clave pública, el ataque clásico) y el {@code kid} dado. */
    public static String hs256(byte[] secreto, String kid, JWTClaimsSet claims) {
        try {
            byte[] relleno = new byte[Math.max(32, secreto.length)];
            System.arraycopy(secreto, 0, relleno, 0, secreto.length);
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).keyID(kid).build(), claims);
            jwt.sign(new MACSigner(relleno));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Un JWT sin firma ({@code alg: none}). */
    public static String sinFirma(String kid, JWTClaimsSet claims) {
        String cabecera = "{\"alg\":\"none\",\"typ\":\"JWT\",\"kid\":\"%s\"}".formatted(kid);
        return "%s.%s.".formatted(base64(cabecera), base64(claims.toString()));
    }

    private static String base64(String texto) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(texto.getBytes(StandardCharsets.UTF_8));
    }
}
