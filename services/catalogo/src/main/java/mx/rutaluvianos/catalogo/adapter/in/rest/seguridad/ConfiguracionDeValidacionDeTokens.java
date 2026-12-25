package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;

/**
 * Valida los accesos RS256 que emite `identidad`, leyendo su JWKS ({@code GET /.well-known/jwks.json}).
 * Aquí <strong>no hay ninguna clave</strong>: solo una URL. Todo es configuración
 * ({@code rutaluvianos.jwt.*}, variables {@code CATALOGO_JWT_*} y {@code CATALOGO_JWKS_*}).
 *
 * <p><strong>El JWKS:</strong> se guarda en caché ({@code jwks-cache-ttl}); ante un {@code kid} que el caché
 * no conoce se vuelve a pedir (así se sigue una rotación de clave), con un mínimo de
 * {@code jwks-espera-minima} entre descargas para que un {@code kid} inventado no martille a `identidad`.
 * <strong>No hay tolerancia a caídas</strong>: si el caché venció y el JWKS no responde, no se puede
 * verificar nada y todo token se rechaza con 401. Una clave retirada deja de servir en cuanto vence el caché.</p>
 *
 * <p><strong>El token</strong> debe: firmar con RS256 y un {@code kid} que el JWKS conozca
 * ({@link SelectorDeClaveRs256}); no estar vencido (con la tolerancia de reloj configurada); traer el emisor
 * configurado; traer la audiencia si se configuró una; y tener la forma de un acceso de `identidad`
 * ({@link ValidadorDeClaimsDeAcceso}).</p>
 */
@Configuration
public class ConfiguracionDeValidacionDeTokens {

    @Bean
    JWKSource<SecurityContext> fuenteDeClavesDeIdentidad(
            @Value("${rutaluvianos.jwt.jwks-url}") String urlDelJwks,
            @Value("${rutaluvianos.jwt.jwks-cache-ttl}") Duration vigenciaDelCache,
            @Value("${rutaluvianos.jwt.jwks-espera-minima}") Duration esperaMinima,
            @Value("${rutaluvianos.jwt.jwks-tiempo-de-conexion}") Duration tiempoDeConexion,
            @Value("${rutaluvianos.jwt.jwks-tiempo-de-lectura}") Duration tiempoDeLectura,
            @Value("${rutaluvianos.entorno}") String entorno) {
        if (urlDelJwks == null || urlDelJwks.isBlank()) {
            throw new IllegalStateException("rutaluvianos.jwt.jwks-url es obligatorio: sin JWKS no hay forma de validar tokens");
        }
        if (!ENTORNOS.contains(entorno)) {
            throw new IllegalStateException(
                    "rutaluvianos.entorno (ENTORNO) debe ser desarrollo, qa o produccion: un valor distinto no se acepta");
        }
        URL url;
        try {
            url = URI.create(urlDelJwks.trim()).toURL();
        } catch (IllegalArgumentException | MalformedURLException invalida) {
            throw new IllegalStateException("rutaluvianos.jwt.jwks-url no es una URL valida");
        }
        exigirHttpsEnProduccion(url, entorno);
        return fuente(url, vigenciaDelCache, esperaMinima, tiempoDeConexion, tiempoDeLectura, Clock.systemUTC());
    }

    /** La fuente con el reloj a la vista (las pruebas lo controlan). */
    static JWKSource<SecurityContext> fuente(URL url, Duration vigenciaDelCache, Duration esperaMinima,
            Duration tiempoDeConexion, Duration tiempoDeLectura, Clock reloj) {
        DefaultResourceRetriever descargador = new DefaultResourceRetriever(
                (int) tiempoDeConexion.toMillis(), (int) tiempoDeLectura.toMillis(), TAMANO_MAXIMO_DEL_JWKS);
        return new FuenteDeClavesConCache(() -> JWKSet.parse(descargador.retrieveResource(url).getContent()),
                reloj, vigenciaDelCache, esperaMinima);
    }

    private static final List<String> ENTORNOS = List.of("desarrollo", "qa", "produccion");

    /**
     * En producción el JWKS viaja por {@code https}: con {@code http} quien esté en medio cambiaría las claves y
     * firmaría los tokens que quiera. La única excepción es el propio equipo (loopback), donde no hay red de por
     * medio. Se mira el texto del host, sin resolver nombres.
     */
    static void exigirHttpsEnProduccion(URL url, String entorno) {
        if (!"produccion".equals(entorno) || "https".equalsIgnoreCase(url.getProtocol())) {
            return;
        }
        String host = url.getHost().toLowerCase(java.util.Locale.ROOT);
        boolean loopback = host.equals("localhost") || host.equals("[::1]") || host.equals("::1")
                || host.matches("127(\\.(25[0-5]|2[0-4][0-9]|1?[0-9]{1,2})){3}");
        if (!"http".equalsIgnoreCase(url.getProtocol()) || !loopback) {
            throw new IllegalStateException(
                    "En produccion rutaluvianos.jwt.jwks-url debe usar https (solo se admite http en el propio equipo)");
        }
    }

    /** Un JWKS legítimo pesa unos cientos de bytes: 64 KB sobran y acotan lo que se lee de la red. */
    private static final int TAMANO_MAXIMO_DEL_JWKS = 64 * 1024;

    @Bean
    JwtDecoder decodificadorDeServicio(JWKSource<SecurityContext> fuente,
            @Value("${rutaluvianos.jwt.emisor}") String emisor,
            @Value("${rutaluvianos.jwt.audiencia-de-servicio}") String audienciaDeServicio,
            @Value("${rutaluvianos.jwt.tolerancia-de-reloj}") Duration tolerancia,
            @Value("${rutaluvianos.registro.fallos-de-token-ventana}") Duration ventanaDelRegistro) {
        return decodificadorDeServicio(fuente, emisor, audienciaDeServicio, tolerancia, Clock.systemUTC(), ventanaDelRegistro);
    }

    @Bean
    JwtDecoder decodificadorDeAcceso(JWKSource<SecurityContext> fuente,
            @Value("${rutaluvianos.jwt.emisor}") String emisor,
            @Value("${rutaluvianos.jwt.audiencia:}") String audiencia,
            @Value("${rutaluvianos.jwt.tolerancia-de-reloj}") Duration tolerancia,
            @Value("${rutaluvianos.registro.fallos-de-token-ventana}") Duration ventanaDelRegistro) {
        return decodificador(fuente, emisor, audiencia, tolerancia, Clock.systemUTC(), ventanaDelRegistro);
    }

    /** Lo mismo con el reloj a la vista: las pruebas lo controlan en vez de dormir o confiar en la hora real. */
    static JwtDecoder decodificador(JWKSource<SecurityContext> fuente, String emisor, String audiencia,
            Duration tolerancia, Clock reloj, Duration ventanaDelRegistro) {
        if (emisor == null || emisor.isBlank()) {
            throw new IllegalStateException("rutaluvianos.jwt.emisor es obligatorio: sin emisor cualquiera firmaria");
        }
        DefaultJWTProcessor<SecurityContext> procesador = new DefaultJWTProcessor<>();
        procesador.setJWSKeySelector(new SelectorDeClaveRs256(fuente));
        // Los claims los valida el validador de Spring (abajo), igual que NimbusJwtDecoder.withPublicKey.
        procesador.setJWTClaimsSetVerifier((claims, contexto) -> { });

        List<OAuth2TokenValidator<Jwt>> validadores = new ArrayList<>();
        JwtTimestampValidator vigencia = new JwtTimestampValidator(tolerancia);
        vigencia.setClock(reloj);
        validadores.add(vigencia);
        validadores.add(new JwtIssuerValidator(emisor.trim()));
        if (audiencia != null && !audiencia.isBlank()) {
            validadores.add(conAudiencia(audiencia.trim()));
        }
        validadores.add(new ValidadorDeClaimsDeAcceso());

        NimbusJwtDecoder decodificador = new NimbusJwtDecoder(procesador);
        decodificador.setJwtValidator(new DelegatingOAuth2TokenValidator<>(validadores));
        return new DecodificadorQueFallaCerrado(decodificador, reloj, ventanaDelRegistro);
    }

    /**
     * El decodificador de los tokens de SERVICIO ({@code /interno/**}): misma firma RS256 y mismo JWKS que los accesos, pero la
     * audiencia es OBLIGATORIA (un token pedido para otro servicio no vale aquí) y los claims son los de un servicio
     * ({@link ValidadorDeClaimsDeServicio}). Un acceso de persona no pasa y un token de servicio no pasa como acceso.
     */
    static JwtDecoder decodificadorDeServicio(JWKSource<SecurityContext> fuente, String emisor, String audiencia,
            Duration tolerancia, Clock reloj, Duration ventanaDelRegistro) {
        if (emisor == null || emisor.isBlank()) {
            throw new IllegalStateException("rutaluvianos.jwt.emisor es obligatorio: sin emisor cualquiera firmaria");
        }
        if (audiencia == null || audiencia.isBlank()) {
            throw new IllegalStateException(
                    "rutaluvianos.jwt.audiencia-de-servicio es obligatoria: sin audiencia un token de otro servicio valdria");
        }
        DefaultJWTProcessor<SecurityContext> procesador = new DefaultJWTProcessor<>();
        procesador.setJWSKeySelector(new SelectorDeClaveRs256(fuente));
        procesador.setJWTClaimsSetVerifier((claims, contexto) -> { });

        List<OAuth2TokenValidator<Jwt>> validadores = new ArrayList<>();
        JwtTimestampValidator vigencia = new JwtTimestampValidator(tolerancia);
        vigencia.setClock(reloj);
        validadores.add(vigencia);
        validadores.add(new JwtIssuerValidator(emisor.trim()));
        validadores.add(conAudiencia(audiencia.trim()));
        validadores.add(new ValidadorDeClaimsDeServicio());

        NimbusJwtDecoder decodificador = new NimbusJwtDecoder(procesador);
        decodificador.setJwtValidator(new DelegatingOAuth2TokenValidator<>(validadores));
        return new DecodificadorQueFallaCerrado(decodificador, reloj, ventanaDelRegistro);
    }

    private static OAuth2TokenValidator<Jwt> conAudiencia(String esperada) {
        OAuth2Error error = new OAuth2Error("invalid_token", "La audiencia del token no es la esperada", null);
        return token -> token.getAudience() != null && token.getAudience().contains(esperada)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(error);
    }
}
