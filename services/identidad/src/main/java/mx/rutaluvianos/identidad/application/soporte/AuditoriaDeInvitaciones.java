package mx.rutaluvianos.identidad.application.soporte;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import mx.rutaluvianos.identidad.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.PermisoUsado;

/**
 * Los eventos de auditoría de la invitación (docs/83 I22, U1, U2): quién invitó, a quién (enmascarado),
 * con qué rol y cuándo. Un solo lugar para que los nombres de las acciones no se escriban a mano.
 *
 * <p><strong>Nunca el valor del enlace ni su huella, ni la contraseña</strong> (I15, U4): el evento ni
 * siquiera recibe esos datos. A quién se invitó va con {@link Enmascarador#correo}. El rechazo de un
 * enlace guarda solo el tipo de rechazo, que es interno: la respuesta HTTP es la misma para todos.</p>
 */
public final class AuditoriaDeInvitaciones {

    public static final String ENTIDAD = "invitacion";

    public static final String INVITAR = "INVITAR_PERSONA";
    public static final String ANULAR = "ANULAR_INVITACION";
    public static final String ACEPTAR = "ACEPTAR_INVITACION";

    private AuditoriaDeInvitaciones() {
    }

    /** Evento de éxito o de rechazo con lo común; el llamador agrega los datos propios. */
    public static EventoDeAuditoria evento(String accion, ResultadoDeAuditoria resultado, UUID quien,
            UUID invitacionId, UUID negocioId, PermisoUsado permiso, Instant ahora, String ip,
            String userAgent, Map<String, Object> datos) {
        EventoDeAuditoria evento = EventoDeAuditoria.nuevo(accion, ENTIDAD, resultado,
                OrigenDeAuditoria.WEB, ahora)
                .desde(ip, userAgent)
                .conDatos(null, datos);
        if (quien != null) {
            evento = evento.porUsuario(quien);
        }
        if (invitacionId != null) {
            evento = evento.sobre(invitacionId);
        }
        if (negocioId != null) {
            evento = evento.delNegocio(negocioId);
        }
        if (permiso != null) {
            evento = evento.conPermiso(permiso);
        }
        return evento;
    }

    /** Datos de un rechazo: solo el tipo, que no revela nada que la respuesta no diga. */
    public static Map<String, Object> deRechazo(Exception rechazo, String rol, String correoEnmascarado) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("motivo", rechazo.getClass().getSimpleName());
        if (rol != null) {
            datos.put("rol", rol);
        }
        if (correoEnmascarado != null) {
            datos.put("correo", correoEnmascarado);
        }
        return datos;
    }
}
