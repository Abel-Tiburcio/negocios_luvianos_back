package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.util.Collection;
import java.util.List;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Exige que el token tenga la forma de un <strong>acceso completo</strong> de `identidad` (docs/70 §3):
 *
 * <ul>
 *   <li>{@code exp} presente (el validador de tiempo de Spring deja pasar un token sin {@code exp}, o sea,
 *       eterno);</li>
 *   <li>{@code sub} es un UUID;</li>
 *   <li>el claim {@code rol} existe y es una lista de textos (vacía es válida: es alguien sin roles);</li>
 *   <li>sin {@code prp}: los accesos intermedios (segundo paso, cambio de contraseña) van firmados con la
 *       misma clave, pero no son un acceso.</li>
 * </ul>
 */
public final class ValidadorDeClaimsDeAcceso implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error ERROR = new OAuth2Error("invalid_token", "El token no es un acceso valido", null);

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        if (token.getExpiresAt() == null
                || ActorDelToken.uuidEstricto(token.getSubject()).isEmpty()
                || token.hasClaim("prp")
                || !esListaDeTextos(token.getClaim("rol"))) {
            return OAuth2TokenValidatorResult.failure(ERROR);
        }
        return OAuth2TokenValidatorResult.success();
    }

    private static boolean esListaDeTextos(Object valor) {
        if (!(valor instanceof Collection<?> coleccion)) {
            return false;
        }
        return List.copyOf(coleccion).stream().allMatch(String.class::isInstance);
    }
}
