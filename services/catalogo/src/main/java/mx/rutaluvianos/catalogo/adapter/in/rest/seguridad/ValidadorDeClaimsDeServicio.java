package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.util.regex.Pattern;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Exige que el token tenga la forma de un <strong>token de servicio</strong> (docs/94, decisión 1; decisión 263 de docs/84): lo
 * firma `identidad` (RS256, ya verificado antes por el decodificador) y dice quién es el servicio que llama.
 *
 * <ul>
 *   <li>{@code exp} presente (un token de servicio eterno no existe);</li>
 *   <li>{@code tipo} es exactamente el texto {@code servicio}: un acceso de persona nunca lo trae;</li>
 *   <li>{@code sub} es el nombre del servicio ({@code pedidos}, {@code envios}...): minúsculas, dígitos, guion y guion bajo;</li>
 *   <li>sin {@code prp}: los accesos intermedios van firmados con la misma clave pero no son un acceso.</li>
 * </ul>
 *
 * <p>La audiencia ({@code catalogo}) la exige el decodificador, aparte. Qué servicio puede llamar a qué ruta no se decide aquí
 * sino en {@link AutorizacionDeServicio}.</p>
 */
public final class ValidadorDeClaimsDeServicio implements OAuth2TokenValidator<Jwt> {

    static final String CLAIM_TIPO = "tipo";
    static final String TIPO_SERVICIO = "servicio";

    private static final Pattern NOMBRE_DE_SERVICIO = Pattern.compile("[a-z][a-z0-9_-]{0,63}");
    private static final OAuth2Error ERROR = new OAuth2Error("invalid_token", "El token no es de un servicio", null);

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        boolean esDeServicio = token.getExpiresAt() != null
                && token.getClaim(CLAIM_TIPO) instanceof String tipo && TIPO_SERVICIO.equals(tipo)
                && token.getSubject() != null && NOMBRE_DE_SERVICIO.matcher(token.getSubject()).matches()
                && !token.hasClaim("prp");
        return esDeServicio ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(ERROR);
    }
}
