package mx.rutaluvianos.identidad.adapter.out.seguridad;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.JWSKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;

import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.domain.valor.SesionId;

/**
 * Firma y validación del JWT de acceso con <strong>RS256</strong> (decisión 241, docs/83 §2).
 *
 * <p><strong>La clave privada no está en el repositorio.</strong> Se carga de la configuración, de una
 * de dos formas (y solo una):</p>
 *
 * <ul>
 *   <li>{@code rutaluvianos.jwt.clave-privada-ruta} ({@code IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA}): ruta de
 *       un archivo PEM PKCS#8 fuera del repositorio, con permisos de lectura solo para el servicio.
 *       Es la forma recomendada (montada como secreto del servidor).</li>
 *   <li>{@code rutaluvianos.jwt.clave-privada} ({@code IDENTIDAD_JWT_CLAVE_PRIVADA}): el PEM completo
 *       en la variable de entorno (los saltos de línea pueden ir como {@code \n} literal).</li>
 * </ul>
 *
 * <p>Si no hay ninguna, si hay las dos, si el PEM no se puede leer o no es una clave RSA de al menos
 * 2048 bits, <strong>el servicio no arranca</strong> (J10). Nunca se genera una clave «al vuelo»: una
 * clave efímera reiniciaría todas las sesiones en cada despliegue y escondería un error de
 * configuración. Los mensajes de error no incluyen ningún trozo de la clave y no encadenan la causa
 * original (la excepción de la librería podría traer fragmentos de lo leído).</p>
 *
 * <p>El {@code kid} es la huella RFC 7638 de la clave pública: sale solo de la clave, así que no hay
 * nada más que configurar ni que desincronizar, y cambia si cambia la clave.</p>
 *
 * <p><strong>Validación:</strong> el decodificador usa <em>solo la clave pública</em> y un selector de
 * claves propio que exige {@code alg = RS256} <em>y</em> el {@code kid} de la clave conocida. Eso
 * rechaza HS256 (incluido el ataque de confusión que firma con la pública como secreto), {@code none},
 * tokens sin {@code kid} o con un {@code kid} desconocido, y firmas de otra clave. Además se validan
 * el emisor, el vencimiento (con la tolerancia de reloj de 60 s de Spring Security) y la lista negra
 * de sesiones cerradas (decisión 194).</p>
 */
@Configuration
public class ConfiguracionDeTokensJwt {

    private static final Logger REGISTRO = LoggerFactory.getLogger(ConfiguracionDeTokensJwt.class);

    /** Menos de 2048 bits ya no se considera RSA seguro para firmar. */
    private static final int BITS_MINIMOS = 2048;

    private final RSAKey claveCompleta;
    private final String emisor;

    public ConfiguracionDeTokensJwt(
            @Value("${rutaluvianos.jwt.clave-privada:}") String clavePrivada,
            @Value("${rutaluvianos.jwt.clave-privada-ruta:}") String clavePrivadaRuta,
            @Value("${rutaluvianos.jwt.emisor}") String emisor) {
        this.emisor = exigirEmisor(emisor);
        this.claveCompleta = construirClave(leerPem(clavePrivada, clavePrivadaRuta));
        // Solo el kid (público). Nunca la clave ni el token.
        REGISTRO.info("Firma del JWT de acceso: RS256, kid={}", claveCompleta.getKeyID());
    }

    /** El codificador firma con la privada; el {@code kid} sale en la cabecera. */
    @Bean
    JwtEncoder codificadorDeJwt() {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(claveCompleta)));
    }

    /**
     * El conjunto público de claves (JWKS): lo único que se publica y lo único con que se valida.
     * {@code toPublicJWKSet()} elimina los parámetros privados de la clave.
     */
    @Bean
    JWKSet conjuntoPublicoDeClaves() {
        return new JWKSet(claveCompleta).toPublicJWKSet();
    }

    @Bean
    @Primary
    JwtDecoder decodificadorDeJwt(SesionesRevocadas revocadas) {
        NimbusJwtDecoder decodificador = decodificadorRs256(claveCompleta);
        decodificador.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(), new JwtIssuerValidator(emisor),
                noEsAccesoIntermedio(), noEstaRevocada(revocadas)));
        return decodificador;
    }

    /**
     * El decodificador del <strong>acceso intermedio</strong> del segundo paso (docs/83 S3, S4): misma
     * firma RS256 con {@code kid}, mismo emisor y vencimiento, pero exige {@code prp=segundo-paso}. Un
     * acceso completo no sirve aquí y el intermedio no sirve en el decodificador principal.
     */
    @Bean
    JwtDecoder decodificadorIntermedio(SesionesRevocadas revocadas) {
        NimbusJwtDecoder decodificador = decodificadorRs256(claveCompleta);
        OAuth2Error error = new OAuth2Error("invalid_token", "El acceso intermedio no es válido", null);
        OAuth2TokenValidator<Jwt> propositoCorrecto = token ->
                EmisorDeTokensJwt.PROPOSITO_SEGUNDO_PASO.equals(
                        token.getClaimAsString(EmisorDeTokensJwt.CLAIM_PROPOSITO))
                        && token.getClaimAsString("sid") == null
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(error);
        decodificador.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(), new JwtIssuerValidator(emisor), propositoCorrecto,
                noEstaGastado(revocadas)));
        return decodificador;
    }

    /**
     * El decodificador del <strong>acceso intermedio del cambio de contraseña</strong> (decisión 270, docs/85
     * T3 y T4): igual de estricto que el del segundo paso pero exige {@code prp=cambio-contrasena}. El del
     * segundo paso no sirve aquí, este no sirve en el segundo paso ni en el decodificador principal, y su
     * {@code jti} se gasta al cambiar la contraseña (un solo uso).
     */
    @Bean
    JwtDecoder decodificadorDeCambioDeContrasena(SesionesRevocadas revocadas) {
        NimbusJwtDecoder decodificador = decodificadorRs256(claveCompleta);
        OAuth2Error error = new OAuth2Error("invalid_token", "El acceso intermedio no es válido", null);
        OAuth2TokenValidator<Jwt> propositoCorrecto = token ->
                EmisorDeTokensJwt.PROPOSITO_CAMBIO_DE_CONTRASENA.equals(
                        token.getClaimAsString(EmisorDeTokensJwt.CLAIM_PROPOSITO))
                        && token.getClaimAsString("sid") == null
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(error);
        decodificador.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(), new JwtIssuerValidator(emisor), propositoCorrecto,
                noEstaGastado(revocadas)));
        return decodificador;
    }

    /** El acceso intermedio es de un solo uso: su {@code jti} se gasta al completar el segundo paso. */
    private static OAuth2TokenValidator<Jwt> noEstaGastado(SesionesRevocadas revocadas) {
        OAuth2Error error = new OAuth2Error("invalid_token", "El acceso intermedio ya no es válido", null);
        return token -> {
            try {
                return token != null && token.getId() != null
                        && !revocadas.estaRevocada(SesionId.de(token.getId()))
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(error);
            } catch (RuntimeException jtiImposible) {
                return OAuth2TokenValidatorResult.failure(error);
            }
        };
    }

    /**
     * Rechaza el acceso intermedio en todo decodificador que no sea el suyo (defensa en profundidad: sin
     * {@code sid} ya lo rechazaría {@link #noEstaRevocada}, pero esa regla no debe ser la única).
     */
    private static OAuth2TokenValidator<Jwt> noEsAccesoIntermedio() {
        OAuth2Error error = new OAuth2Error("invalid_token", "La sesión ya no es válida", null);
        return token -> token != null && token.getClaim(EmisorDeTokensJwt.CLAIM_PROPOSITO) == null
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(error);
    }

    /**
     * Decodificador <strong>tolerante</strong>, solo para cerrar sesion (idempotencia, docs/59 §3.6).
     *
     * <p>Verifica la <strong>firma</strong> (nadie puede inventarse un {@code sid} ajeno) pero
     * <strong>no</strong> la expiracion ni la lista negra: cerrar dos veces, o cerrar con un token ya
     * vencido, tiene que devolver <strong>204</strong> y no 401. Si la firma no es valida el cierre no
     * hace nada y tambien responde 204: no se filtra si el token era bueno o malo.</p>
     */
    @Bean
    JwtDecoder decodificadorDeCierre() {
        NimbusJwtDecoder decodificador = decodificadorRs256(claveCompleta);
        decodificador.setJwtValidator(token -> OAuth2TokenValidatorResult.success());
        return decodificador;
    }

    /**
     * Decodificador que valida solo con la clave pública y solo acepta RS256 con el {@code kid}
     * conocido. Se arma con un selector propio porque el que trae Spring para una clave pública
     * ignora el {@code kid}: un token sin {@code kid} pasaría.
     */
    private static NimbusJwtDecoder decodificadorRs256(RSAKey completa) {
        RSAPublicKey publica;
        try {
            publica = completa.toRSAPublicKey();
        } catch (JOSEException imposible) {
            throw new IllegalStateException("No se pudo obtener la clave pública de firma del JWT");
        }
        String kidConocido = completa.getKeyID();
        JWSKeySelector<SecurityContext> selector = (cabecera, contexto) ->
                JWSAlgorithm.RS256.equals(cabecera.getAlgorithm())
                        && kidConocido.equals(cabecera.getKeyID())
                        ? List.of(publica)
                        : List.of();
        DefaultJWTProcessor<SecurityContext> procesador = new DefaultJWTProcessor<>();
        procesador.setJWSKeySelector(selector);
        // Igual que NimbusJwtDecoder.withPublicKey: los claims los valida el validador de Spring.
        procesador.setJWTClaimsSetVerifier((claims, contexto) -> { });
        return new NimbusJwtDecoder(procesador);
    }

    /**
     * El validador que consulta la lista negra de accesos cerrados (decision 194, docs/71 §1.5).
     *
     * <p>Se registra en el decodificador para que el 401 salga por el punto de entrada de siempre.
     * Si el {@code sid} no esta o no es un UUID, el token no lo emitio este servicio: tambien se
     * rechaza. El error es generico a proposito: no se distingue «cerrada» de «no existe» ni en el
     * cuerpo ni en el registro.</p>
     *
     * <p>La lista vive en memoria y no sirve con mas de una instancia: entonces pasa a Redis
     * (deuda en docs/71 §5).</p>
     */
    private static OAuth2TokenValidator<Jwt> noEstaRevocada(SesionesRevocadas revocadas) {
        OAuth2Error error = new OAuth2Error(
                "invalid_token", "La sesión ya no es válida", null);
        return token -> {
            if (token == null) {
                return OAuth2TokenValidatorResult
                        .failure(error);
            }
            String sid = token.getClaimAsString("sid");
            if (sid == null || sid.isBlank()) {
                return OAuth2TokenValidatorResult
                        .failure(error);
            }
            try {
                if (revocadas.estaRevocada(SesionId.de(sid))) {
                    return OAuth2TokenValidatorResult
                            .failure(error);
                }
            } catch (RuntimeException sidImposible) {
                return OAuth2TokenValidatorResult
                        .failure(error);
            }
            return OAuth2TokenValidatorResult.success();
        };
    }

    // ------------------------------------------------------------------
    // Carga de la clave privada
    // ------------------------------------------------------------------

    /**
     * El texto PEM de la clave, venga de la ruta o de la variable. Exactamente una de las dos.
     *
     * <p>Los mensajes dicen qué definir, nunca qué contenía.</p>
     */
    private static String leerPem(String pemEnLinea, String ruta) {
        boolean hayPem = pemEnLinea != null && !pemEnLinea.isBlank();
        boolean hayRuta = ruta != null && !ruta.isBlank();
        if (hayPem && hayRuta) {
            throw new IllegalStateException("""
                    Hay dos claves privadas de firma configuradas: rutaluvianos.jwt.clave-privada y \
                    rutaluvianos.jwt.clave-privada-ruta. Deja solo una (IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA \
                    es la recomendada).""");
        }
        if (!hayPem && !hayRuta) {
            throw new IllegalStateException("""
                    Falta la clave privada de firma del JWT: el token de acceso se firma con RS256 y \
                    sin clave el servicio no puede emitir ni validar sesiones. Define \
                    IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA (ruta de un PEM PKCS#8) o IDENTIDAD_JWT_CLAVE_PRIVADA \
                    (el PEM) antes de arrancar. Genera una con: \
                    openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048""");
        }
        if (hayPem) {
            return pemEnLinea.replace("\\n", "\n");
        }
        try {
            return Files.readString(Path.of(ruta.trim()), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException noSePudoLeer) {
            // Sin encadenar la causa: lo que se pueda leer del archivo no debe viajar en un mensaje.
            throw new IllegalStateException("""
                    No se pudo leer la clave privada de firma del JWT en la ruta configurada en \
                    rutaluvianos.jwt.clave-privada-ruta (¿existe y el servicio puede leerla?)""");
        }
    }

    /** Del PEM PKCS#8 a una {@link RSAKey} con el {@code kid} de su huella pública. */
    private static RSAKey construirClave(String pem) {
        String limpio = pem.strip();
        if (limpio.contains("BEGIN ENCRYPTED PRIVATE KEY")) {
            throw claveInvalida("está cifrada con contraseña y el servicio no tiene dónde recibirla");
        }
        if (limpio.contains("BEGIN RSA PRIVATE KEY")) {
            throw claveInvalida("""
                    está en formato PKCS#1; conviértela con: \
                    openssl pkcs8 -topk8 -nocrypt -in clave.pem -out clave-pkcs8.pem""");
        }
        String base64 = limpio
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        if (!limpio.startsWith("-----BEGIN PRIVATE KEY-----") || base64.isEmpty()) {
            throw claveInvalida("no es un PEM PKCS#8 (-----BEGIN PRIVATE KEY-----)");
        }
        try {
            byte[] der = Base64.getDecoder().decode(base64);
            KeyFactory fabrica = KeyFactory.getInstance("RSA");
            if (!(fabrica.generatePrivate(new PKCS8EncodedKeySpec(der)) instanceof RSAPrivateCrtKey privada)) {
                throw claveInvalida("no es una clave RSA completa");
            }
            if (privada.getModulus().bitLength() < BITS_MINIMOS) {
                throw claveInvalida("mide %d bits y RS256 exige %d como mínimo"
                        .formatted(privada.getModulus().bitLength(), BITS_MINIMOS));
            }
            RSAPublicKey publica = (RSAPublicKey) fabrica.generatePublic(
                    new RSAPublicKeySpec(privada.getModulus(), privada.getPublicExponent()));
            String kid = new RSAKey.Builder(publica).build().computeThumbprint().toString();
            return new RSAKey.Builder(publica)
                    .privateKey(privada)
                    .keyID(kid)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .build();
        } catch (IllegalStateException yaExplicada) {
            throw yaExplicada;
        } catch (GeneralSecurityException | IllegalArgumentException | JOSEException ilegible) {
            // Sin encadenar la causa (podría citar fragmentos de la clave).
            throw claveInvalida("no se pudo interpretar como una clave RSA PKCS#8 válida");
        }
    }

    private static IllegalStateException claveInvalida(String motivo) {
        return new IllegalStateException(
                "La clave privada de firma del JWT es inválida: %s.".formatted(motivo));
    }

    private static String exigirEmisor(String emisor) {
        Objects.requireNonNull(emisor, "rutaluvianos.jwt.emisor es obligatorio");
        if (emisor.isBlank()) {
            throw new IllegalStateException(
                    "rutaluvianos.jwt.emisor no puede quedar vacío: es el claim iss del token");
        }
        return emisor.trim();
    }
}
