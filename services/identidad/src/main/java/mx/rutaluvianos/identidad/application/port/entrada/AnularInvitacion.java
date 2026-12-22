package mx.rutaluvianos.identidad.application.port.entrada;

import mx.rutaluvianos.identidad.application.dto.SolicitudDeAnulacionDeInvitacion;

/** Anular una invitación pendiente: su enlace deja de valer (docs/83 I14). */
public interface AnularInvitacion {

    /**
     * Idempotente: una invitación que no existe o ya está anulada responde igual (no sirve para
     * averiguar qué identificadores son reales).
     *
     * @throws mx.rutaluvianos.identidad.domain.error.SinPermisoParaAsignar si no es dueño de ese negocio (o admin, de plataforma)
     * @throws mx.rutaluvianos.identidad.domain.error.TransicionInvalida si ya fue aceptada
     */
    void ejecutar(SolicitudDeAnulacionDeInvitacion solicitud);
}
