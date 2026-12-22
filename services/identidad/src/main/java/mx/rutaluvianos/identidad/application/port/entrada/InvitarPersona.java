package mx.rutaluvianos.identidad.application.port.entrada;

import mx.rutaluvianos.identidad.application.dto.InvitacionCreada;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeInvitacion;

/**
 * Invitar por correo a un empleado (dueño de ese negocio) o al personal de plataforma (admin)
 * (docs/83 I1 a I10, decisiones 218 y 257).
 */
public interface InvitarPersona {

    /**
     * @return la invitación creada, sin el valor del enlace; la respuesta no depende de si el correo tiene cuenta
     * @throws mx.rutaluvianos.identidad.domain.error.SinPermisoParaAsignar si no es dueño de ese negocio
     *         (o admin, para plataforma) o el rol pasa de su techo
     * @throws mx.rutaluvianos.identidad.domain.error.AmbitoInvalido si el negocio no cuadra con el rol
     * @throws mx.rutaluvianos.identidad.domain.error.NoPuedesAsignarteEseRol si se invita a sí mismo
     */
    InvitacionCreada ejecutar(SolicitudDeInvitacion solicitud);
}
