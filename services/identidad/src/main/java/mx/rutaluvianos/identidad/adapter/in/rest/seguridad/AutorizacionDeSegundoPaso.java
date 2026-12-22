package mx.rutaluvianos.identidad.adapter.in.rest.seguridad;

import java.util.List;
import java.util.function.Supplier;

import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import mx.rutaluvianos.identidad.application.soporte.MarcaDeSegundoPaso;
import mx.rutaluvianos.identidad.domain.politica.SegundoPasoObligatorio;

/**
 * El mecanismo reutilizable que <strong>exige la marca {@code amr}</strong> de haber pasado el segundo
 * paso (docs/83 S22). Hay dos reglas, para dos usos:
 *
 * <ul>
 *   <li>{@link #exigirSiempre()}: la ruta es de administración de plataforma. Sin la marca, 403, sea
 *       quien sea y diga el token lo que diga de sus roles. Se aplica a todo {@code /v1/admin/**}.</li>
 *   <li>{@link #exigirSiTraeRolDePlataforma()}: la ruta la usan también personas que no son de
 *       plataforma (las rutas de roles las usan los dueños de negocio). Solo se exige la marca cuando el
 *       token <em>trae un rol de plataforma</em> (admin, operador, soporte, cobranza). Un dueño sin esos
 *       roles no nota nada; un admin con un acceso sin la marca (p. ej. un rol que se le dio después de
 *       abrir la sesión) recibe 403 hasta que vuelva a entrar y pase el segundo paso.</li>
 * </ul>
 *
 * <p>El 403 sale por {@code ManejadorDeAccesoDenegado} con el código {@code SEGUNDO_PASO_REQUERIDO}: la
 * decisión deja una marca en la petición y el manejador la lee, para que la app sepa que lo que falta es
 * el segundo paso y no un permiso.</p>
 */
public final class AutorizacionDeSegundoPaso {

    /** Atributo de la petición que dice «se negó por falta del segundo paso». */
    static final String ATRIBUTO_FALTA_EL_SEGUNDO_PASO =
            AutorizacionDeSegundoPaso.class.getName().concat(".FALTA");

    private AutorizacionDeSegundoPaso() {
    }

    public static AuthorizationManager<RequestAuthorizationContext> exigirSiempre() {
        return (autenticacion, contexto) -> decidir(autenticacion, contexto, true);
    }

    public static AuthorizationManager<RequestAuthorizationContext> exigirSiTraeRolDePlataforma() {
        return (autenticacion, contexto) -> decidir(autenticacion, contexto, false);
    }

    private static AuthorizationDecision decidir(Supplier<Authentication> autenticacion,
            RequestAuthorizationContext contexto, boolean siempre) {
        Authentication actual = autenticacion.get();
        if (!(actual instanceof JwtAuthenticationToken conJwt) || !conJwt.isAuthenticated()) {
            return new AuthorizationDecision(false);
        }
        Jwt token = conJwt.getToken();
        boolean exige = siempre || traeRolDePlataforma(token);
        if (!exige || pasoElSegundoPaso(token)) {
            return new AuthorizationDecision(true);
        }
        contexto.getRequest().setAttribute(ATRIBUTO_FALTA_EL_SEGUNDO_PASO, Boolean.TRUE);
        return new AuthorizationDecision(false);
    }

    /** {@code true} si el acceso lleva {@code amr} con el valor {@code mfa}. */
    public static boolean pasoElSegundoPaso(Jwt token) {
        List<String> amr = token.getClaimAsStringList(MarcaDeSegundoPaso.CLAIM);
        return MarcaDeSegundoPaso.contieneMultifactor(amr);
    }

    /** {@code true} si el claim {@code rol} trae alguno de los roles que exigen segundo paso. */
    public static boolean traeRolDePlataforma(Jwt token) {
        List<String> roles = token.getClaimAsStringList("rol");
        if (roles == null) {
            return false;
        }
        return roles.stream()
                .map(reclamo -> reclamo.contains(":") ? reclamo.substring(0, reclamo.indexOf(':')) : reclamo)
                .anyMatch(SegundoPasoObligatorio::exigeElCodigo);
    }
}
