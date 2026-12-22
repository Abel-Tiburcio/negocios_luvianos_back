package mx.rutaluvianos.identidad.application.soporte;

import java.time.Instant;
import java.util.Map;

import mx.rutaluvianos.identidad.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Los eventos de auditoría de la contraseña (docs/85 C8, C11, W7, T10): un solo lugar para que los
 * nombres de las acciones no se escriban a mano.
 *
 * <p><strong>Nunca la contraseña, ni la actual ni la nueva, ni el código</strong>: el evento ni siquiera
 * recibe esos datos, y además {@code EventoDeAuditoria} tapa cualquier clave que huela a secreto. Los
 * datos son solo «qué pasó»: cuántas sesiones se cerraron, el motivo del rechazo (tipo, no texto).</p>
 */
public final class AuditoriaDeContrasena {

    public static final String ENTIDAD = "usuario";

    public static final String RESTABLECER = "RESTABLECER_CONTRASENA";
    public static final String CAMBIAR = "CAMBIAR_CONTRASENA";
    public static final String CAMBIAR_TEMPORAL = "CAMBIAR_CONTRASENA_TEMPORAL";
    public static final String ENTRADA_CON_TEMPORAL = "ENTRADA_CON_CONTRASENA_TEMPORAL";

    private AuditoriaDeContrasena() {
    }

    public static EventoDeAuditoria ok(String accion, UsuarioId usuario, Instant ahora, String ip,
            String userAgent, Map<String, Object> datos) {
        return evento(accion, ResultadoDeAuditoria.OK, usuario, ahora, ip, userAgent, datos);
    }

    public static EventoDeAuditoria negado(String accion, UsuarioId usuario, Instant ahora, String ip,
            String userAgent, String motivo) {
        return evento(accion, ResultadoDeAuditoria.NEGADO, usuario, ahora, ip, userAgent,
                Map.of("motivo", motivo));
    }

    private static EventoDeAuditoria evento(String accion, ResultadoDeAuditoria resultado, UsuarioId usuario,
            Instant ahora, String ip, String userAgent, Map<String, Object> datos) {
        return EventoDeAuditoria.nuevo(accion, ENTIDAD, resultado, OrigenDeAuditoria.WEB, ahora)
                .porUsuario(usuario.valor())
                .sobre(usuario.valor())
                .desde(ip, userAgent)
                .conDatos(null, datos);
    }
}
