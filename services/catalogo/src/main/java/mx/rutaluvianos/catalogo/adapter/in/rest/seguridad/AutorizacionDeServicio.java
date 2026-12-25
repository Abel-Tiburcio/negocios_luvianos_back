package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.util.Set;
import java.util.function.Supplier;

import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/**
 * Qué servicio puede llamar a cada ruta de {@code /interno/**} (docs/94, decisión 2). El token ya es de un servicio (lo garantizó
 * el decodificador); aquí se comprueba que su {@code sub} esté en la lista de esa ruta, que sale de la configuración. Un servicio
 * válido pero que no está en la lista recibe 403 {@code ACCESO_DENEGADO}; sin token o con un token que no es de servicio, el 401
 * de siempre (no se dice cuál fue la causa).
 */
public final class AutorizacionDeServicio {

    private AutorizacionDeServicio() {
    }

    /** Solo estos servicios (el {@code sub} del token, tal cual). Una lista vacía no deja pasar a nadie. */
    public static AuthorizationManager<RequestAuthorizationContext> soloLosServicios(Set<String> permitidos) {
        Set<String> copia = Set.copyOf(permitidos);
        return (Supplier<Authentication> autenticacion, RequestAuthorizationContext contexto) -> {
            Authentication actual = autenticacion.get();
            boolean permitido = actual instanceof JwtAuthenticationToken conJwt && conJwt.isAuthenticated()
                    && conJwt.getToken().getSubject() != null && copia.contains(conJwt.getToken().getSubject());
            return new AuthorizationDecision(permitido);
        };
    }
}
