package mx.rutaluvianos.identidad.application.port.entrada;

import mx.rutaluvianos.identidad.application.dto.InvitacionAceptada;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAceptacionConSesion;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAltaPorInvitacion;

/**
 * Aceptar una invitación (docs/83 I11, I12, I13, I16 a I22). Dos caminos, según tenga o no cuenta.
 *
 * <p>Un enlace inventado, vencido, gastado, anulado o de otra persona da <strong>siempre</strong> el mismo
 * {@link mx.rutaluvianos.identidad.domain.error.InvitacionInvalida}.</p>
 */
public interface AceptarInvitacion {

    /**
     * Sin cuenta: crea la cuenta (con el correo ya verificado) y le da el rol.
     *
     * @throws mx.rutaluvianos.identidad.domain.error.InvitacionRequiereSesion si el correo ya tiene cuenta
     * @throws mx.rutaluvianos.identidad.domain.error.InvitacionInvalida si el enlace no sirve
     */
    InvitacionAceptada crearCuentaYAceptar(SolicitudDeAltaPorInvitacion solicitud);

    /**
     * Con cuenta: quien tiene la sesión acepta y se le da el rol. El enlace tiene que ser de su correo (I19).
     *
     * @throws mx.rutaluvianos.identidad.domain.error.InvitacionInvalida si el enlace no sirve o es de otra persona
     */
    InvitacionAceptada aceptarConSesion(SolicitudDeAceptacionConSesion solicitud);
}
