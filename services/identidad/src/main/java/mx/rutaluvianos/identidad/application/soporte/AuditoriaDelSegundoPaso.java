package mx.rutaluvianos.identidad.application.soporte;

import java.time.Instant;
import java.util.Map;

import mx.rutaluvianos.identidad.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Los eventos de auditoría de cada paso del segundo paso (docs/83 S24). Un solo lugar para que los
 * nombres de las acciones no se escriban a mano en cada caso de uso.
 *
 * <p>Ningún evento lleva códigos, secretos ni hashes: solo qué pasó, a quién y desde dónde. Las claves
 * de {@code datos} se eligen para que el saneador no las tape de más ({@code restantes}, no
 * {@code codigosRestantes}).</p>
 */
public final class AuditoriaDelSegundoPaso {

    public static final String ENTIDAD = "segundo_paso";

    public static final String APP_INICIADA = "SEGUNDO_PASO_APP_INICIADA";
    public static final String CORREO_ELEGIDO = "SEGUNDO_PASO_CORREO_ELEGIDO";
    public static final String CODIGO_ENVIADO = "SEGUNDO_PASO_CODIGO_ENVIADO";
    public static final String ACTIVADO = "SEGUNDO_PASO_ACTIVADO";
    public static final String VERIFICADO = "SEGUNDO_PASO_VERIFICADO";
    public static final String RECUPERACION_USADA = "SEGUNDO_PASO_RECUPERACION_USADA";
    public static final String FALLIDO = "SEGUNDO_PASO_FALLIDO";
    public static final String BLOQUEADO = "SEGUNDO_PASO_BLOQUEADO";
    public static final String RECHAZADO = "SEGUNDO_PASO_RECHAZADO";

    private AuditoriaDelSegundoPaso() {
    }

    public static EventoDeAuditoria ok(String accion, UsuarioId usuario, Instant ahora, String ip,
            String userAgent, Map<String, Object> datos) {
        return evento(accion, usuario, ResultadoDeAuditoria.OK, ahora, ip, userAgent, datos);
    }

    public static EventoDeAuditoria negado(String accion, UsuarioId usuario, Instant ahora, String ip,
            String userAgent, Map<String, Object> datos) {
        return evento(accion, usuario, ResultadoDeAuditoria.NEGADO, ahora, ip, userAgent, datos);
    }

    private static EventoDeAuditoria evento(String accion, UsuarioId usuario,
            ResultadoDeAuditoria resultado, Instant ahora, String ip, String userAgent,
            Map<String, Object> datos) {
        return EventoDeAuditoria.nuevo(accion, ENTIDAD, resultado, OrigenDeAuditoria.WEB, ahora)
                .porUsuario(usuario.valor())
                .sobre(usuario.valor())
                .desde(ip, userAgent)
                .conDatos(null, datos);
    }
}
