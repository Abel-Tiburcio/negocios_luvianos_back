package mx.rutaluvianos.identidad.adapter.in.rest.seguridad;

import org.springframework.security.oauth2.jwt.Jwt;

import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Lee del <strong>token ya autenticado</strong> quién es y en qué sesión está (docs/70 §3.1).
 *
 * <p>Sustituye a los atributos que dejaba el antiguo {@code FiltroDeToken}: con el resource server,
 * el dato vive en el {@link Jwt} y el controlador lo pide con {@code @AuthenticationPrincipal}. Solo
 * se leen dos claims, {@code sub} y {@code sid}; el resto (correo, teléfono, nombre) no existe en el
 * token.</p>
 *
 * <p>Si el claim no está o no es un UUID, el token lo firmamos nosotros, así que el único motivo
 * posible es que el código que lo emitió esté mal: se responde {@link SesionInvalida} (401) en vez
 * de un 500, porque para el cliente es una sesión que no sirve.</p>
 */
public final class IdentidadDelToken {

    /** Claim con el identificador de la sesión (docs/70 §3.1). */
    private static final String CLAIM_SESION = "sid";

    private IdentidadDelToken() {
    }

    /** Claim {@code sub}: de quién es la sesión. */
    public static UsuarioId usuarioDe(Jwt token) {
        try {
            return UsuarioId.de(token.getSubject());
        } catch (RuntimeException claimImposible) {
            throw new SesionInvalida();
        }
    }

    /** Claim {@code sid}: qué sesión abrió el token (para cerrarla). */
    public static SesionId sesionDe(Jwt token) {
        try {
            return SesionId.de(token.getClaimAsString(CLAIM_SESION));
        } catch (RuntimeException claimImposible) {
            throw new SesionInvalida();
        }
    }
}
