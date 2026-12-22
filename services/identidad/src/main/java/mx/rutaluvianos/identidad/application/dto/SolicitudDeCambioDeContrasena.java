package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Cambiar la contraseña con la sesión abierta (docs/85 §3, decisión 269).
 *
 * <p>{@code usuarioId} y {@code sesionActual} salen <strong>siempre del token ya autenticado</strong>
 * ({@code sub} y {@code sid}), nunca del cuerpo ni de la ruta: no existe forma de pedir el cambio de otra
 * persona (W8). {@code conSegundoPaso} dice si el acceso trae la marca {@code amr=mfa}.</p>
 */
public record SolicitudDeCambioDeContrasena(UsuarioId usuarioId,
                                            SesionId sesionActual,
                                            String actual,
                                            String nueva,
                                            boolean conSegundoPaso,
                                            String ip,
                                            String userAgent) {

    @Override
    public String toString() {
        return "SolicitudDeCambioDeContrasena[usuarioId=%s, sesionActual=%s, ip=%s, contraseñas ocultas]"
                .formatted(usuarioId, sesionActual, Enmascarador.ip(ip));
    }
}
