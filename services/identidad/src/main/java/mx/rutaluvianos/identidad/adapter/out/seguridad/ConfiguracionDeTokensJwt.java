package mx.rutaluvianos.identidad.adapter.out.seguridad;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;

import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.domain.valor.SesionId;

/**
 * Firma y validación del JWT de acceso con HS256 (docs/70 §2 y §3.1).
 *
 * <p><strong>El secreto no está en el repositorio.</strong> Sale de {@code IDENTIDAD_JWT_SECRETO} y
 * el servicio se niega a arrancar si falta o si mide menos de 32 bytes (256 bits, el mínimo de
 * HS256). Esa comprobación es la razón de que el valor por defecto de la propiedad esté en blanco:
 * así el error es este mensaje claro y no un «placeholder no resuelto» de Spring.</p>
 *
 * <p>El <strong>emisor</strong> se valida al decodificar además de al firmar: un token firmado por
 * nosotros pero con otro {@code iss} no vale. El decodificador solo acepta {@code HS256}: si alguien
 * intenta el clásico {@code alg: none} o cambiar el algoritmo en la cabecera, el token se rechaza
 * con 401 antes de mirar los claims.</p>
 *
 * <p>El vencimiento lo comprueba {@link JwtTimestampValidator} (con su tolerancia de reloj de 60 s,
 * la de Spring Security, para no rechazar tokens por unos segundos de desfase entre servidores).</p>
 */
@Configuration
public class ConfiguracionDeTokensJwt {

    /** HS256 firma con una clave de 256 bits: 32 bytes. Menos que eso no es HS256. */
    private static final int BYTES_MINIMOS = 32;

    private final SecretKey clave;
    private final String emisor;

    public ConfiguracionDeTokensJwt(
            @Value("${rutaluvianos.jwt.secreto:}") String secreto,
            @Value("${rutaluvianos.jwt.emisor}") String emisor) {
        this.emisor = exigirEmisor(emisor);
        this.clave = exigirSecreto(secreto);
    }

    @Bean
    JwtEncoder codificadorDeJwt() {
        return new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(clave));
    }

    @Bean
    @Primary
    JwtDecoder decodificadorDeJwt(SesionesRevocadas revocadas) {
        NimbusJwtDecoder decodificador = NimbusJwtDecoder.withSecretKey(clave)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decodificador.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(), new JwtIssuerValidator(emisor),
                noEstaRevocada(revocadas)));
        return decodificador;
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
        NimbusJwtDecoder decodificador = NimbusJwtDecoder.withSecretKey(clave)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decodificador.setJwtValidator(token -> OAuth2TokenValidatorResult.success());
        return decodificador;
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

    /**
     * El secreto de firma, o una excepción que dice qué arreglar.
     *
     * <p>El mensaje <strong>nunca</strong> repite el secreto ni un trozo: solo su longitud (docs/60).</p>
     */
    private static SecretKey exigirSecreto(String secreto) {
        if (secreto == null || secreto.isBlank()) {
            throw new IllegalStateException("""
                    Falta rutaluvianos.jwt.secreto: el token de acceso se firma con HS256 y sin \
                    secreto el servicio no puede emitir ni validar sesiones. Defínelo en la variable \
                    de entorno IDENTIDAD_JWT_SECRETO (mínimo 32 bytes) antes de arrancar.""");
        }
        byte[] bytes = secreto.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < BYTES_MINIMOS) {
            throw new IllegalStateException("""
                    rutaluvianos.jwt.secreto es demasiado corto: %d bytes y HS256 exige %d como \
                    mínimo. Genera uno con IDENTIDAD_JWT_SECRETO y vuelve a arrancar."""
                    .formatted(bytes.length, BYTES_MINIMOS));
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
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
