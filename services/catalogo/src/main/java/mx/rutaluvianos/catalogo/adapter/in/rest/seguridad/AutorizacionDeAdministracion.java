package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.util.function.Supplier;

import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/**
 * Las rutas {@code /v1/admin/**} exigen, <strong>siempre</strong>, ser {@code admin} y que el acceso lleve la marca del
 * segundo paso ({@code amr=mfa}); es la misma regla que `identidad` aplica a sus rutas de administración (docs/59,
 * docs/83 S22). Sin sesión es 401; con sesión que no es admin, 403 {@code ACCESO_DENEGADO}; admin sin la marca,
 * 403 {@code SEGUNDO_PASO_REQUERIDO} (la app sabe que lo que falta es el segundo paso y no un permiso).
 *
 * <p>Además el acceso debe ser de una sesión activa, igual que identidad lo exige: {@code est=ACTIVO} y un {@code sid}
 * que sea un UUID; si no, 401 (la lista de sesiones revocadas vive en `identidad` y no llega aquí: un acceso ya
 * emitido vale hasta que vence, 15 minutos).</p>
 *
 * <p>No distingue «no es admin» de «no existe la ruta»: un dueño de negocio que prueba una ruta de admin recibe
 * lo mismo que cualquiera. La decisión de fondo se repite dentro del caso de uso (segunda puerta).</p>
 */
public final class AutorizacionDeAdministracion {

    /** Atributo de la petición que dice «se negó por falta del segundo paso». */
    static final String ATRIBUTO_FALTA_EL_SEGUNDO_PASO = AutorizacionDeAdministracion.class.getName().concat(".FALTA");

    /** Atributo de la petición que dice «el token no es de una sesión activa» (sin {@code est} o {@code sid} válidos): 401. */
    static final String ATRIBUTO_SESION_NO_VALIDA = AutorizacionDeAdministracion.class.getName().concat(".SESION");

    private AutorizacionDeAdministracion() {
    }

    public static AuthorizationManager<RequestAuthorizationContext> exigirAdminConSegundoPaso() {
        return AutorizacionDeAdministracion::decidir;
    }

    private static AuthorizationDecision decidir(Supplier<Authentication> autenticacion,
            RequestAuthorizationContext contexto) {
        Authentication actual = autenticacion.get();
        if (!(actual instanceof JwtAuthenticationToken conJwt) || !conJwt.isAuthenticated()) {
            return new AuthorizationDecision(false);
        }
        Jwt token = conJwt.getToken();
        if (!ActorDelToken.esDeSesionActiva(token)) {
            contexto.getRequest().setAttribute(ATRIBUTO_SESION_NO_VALIDA, Boolean.TRUE);
            return new AuthorizationDecision(false);
        }
        if (!ActorDelToken.esAdmin(token)) {
            return new AuthorizationDecision(false);
        }
        if (!ActorDelToken.conSegundoPaso(token)) {
            contexto.getRequest().setAttribute(ATRIBUTO_FALTA_EL_SEGUNDO_PASO, Boolean.TRUE);
            return new AuthorizationDecision(false);
        }
        return new AuthorizationDecision(true);
    }
}
