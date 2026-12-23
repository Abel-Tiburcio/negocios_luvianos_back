package mx.rutaluvianos.catalogo.domain.valor;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.politica.SaneadorDeDatosAuditados;

/**
 * Un hecho que queda en la auditoria (decisiones 253 y 254; docs/39 seccion 4.10 y docs/06
 * seccion 4, unidos en un solo registro): quien, que hizo, sobre que, con que permiso, como termino
 * y desde donde.
 *
 * <p><strong>Inmutable y sin secretos.</strong> Es un {@code record}: no hay setters, las
 * modificaciones devuelven otro evento. {@code datosAntes} y {@code datosDespues} pasan por
 * {@link SaneadorDeDatosAuditados} en el constructor, asi que <em>no existe</em> un evento con una
 * contrasena, un token o un codigo dentro: se tapan antes de que nadie los pueda guardar (U4).</p>
 *
 * <p>Solo lleva los campos de los dos documentos. {@code entidad} es el {@code objeto} de docs/39
 * y la {@code entidad} de docs/06 (son la misma cosa). Se arma con {@link #nuevo} y los
 * {@code con...}, por ejemplo:</p>
 *
 * <pre>{@code
 * EventoDeAuditoria.nuevo("ASIGNAR_ROL", "usuario_rol", ResultadoDeAuditoria.OK, OrigenDeAuditoria.WEB, ahora)
 *         .porUsuario(adminId)
 *         .sobre(asignacionId)
 *         .conDatos(null, Map.of("rol", "encargado"));
 * }</pre>
 *
 * @param usuarioId    quien actuo; {@code null} si no hay persona identificada (login fallido, sistema)
 * @param accion       que se hizo, en texto estable (por ejemplo {@code ASIGNAR_ROL})
 * @param entidad      sobre que clase de cosa
 * @param entidadId    sobre cual en concreto, si aplica
 * @param negocioId    negocio del que se trata, si aplica
 * @param permisoUsado con que permiso, si aplica
 * @param resultado    {@code OK} o {@code NEGADO}
 * @param origen       desde donde se hizo
 * @param ip           direccion de red de quien llamo, si se conoce (IPv4 o IPv6)
 * @param userAgent    navegador o app de quien llamo, si se conoce (se recorta a un maximo)
 * @param datosAntes   el dato antes del cambio, ya sin secretos; {@code null} si no aplica
 * @param datosDespues el dato despues del cambio, ya sin secretos; {@code null} si no aplica
 * @param creadoEn     cuando ocurrio (lo da el {@code Reloj}, nunca el reloj de la base)
 */
public record EventoDeAuditoria(
        UUID usuarioId,
        String accion,
        String entidad,
        UUID entidadId,
        UUID negocioId,
        PermisoUsado permisoUsado,
        ResultadoDeAuditoria resultado,
        OrigenDeAuditoria origen,
        String ip,
        String userAgent,
        Map<String, Object> datosAntes,
        Map<String, Object> datosDespues,
        Instant creadoEn) {

    /** Largo maximo de {@code accion} y {@code entidad}. */
    static final int LARGO_MAXIMO_NOMBRE = 100;

    /** El {@code User-Agent} lo manda quien llama: se recorta en vez de rechazar la operacion. */
    static final int LARGO_MAXIMO_USER_AGENT = 512;

    private static final int LARGO_MAXIMO_IP = 45;

    public EventoDeAuditoria {
        accion = obligatorio(accion, "La accion de la auditoria es obligatoria");
        entidad = obligatorio(entidad, "La entidad de la auditoria es obligatoria");
        Objects.requireNonNull(resultado, "El resultado de la auditoria es obligatorio");
        Objects.requireNonNull(origen, "El origen de la auditoria es obligatorio");
        Objects.requireNonNull(creadoEn, "La fecha de la auditoria es obligatoria");
        if (accion.length() > LARGO_MAXIMO_NOMBRE || entidad.length() > LARGO_MAXIMO_NOMBRE) {
            throw new IllegalArgumentException("La accion y la entidad no pueden pasar de %d caracteres"
                    .formatted(LARGO_MAXIMO_NOMBRE));
        }
        ip = ipValida(ip);
        userAgent = recortar(userAgent);
        datosAntes = SaneadorDeDatosAuditados.sanear(datosAntes);
        datosDespues = SaneadorDeDatosAuditados.sanear(datosDespues);
    }

    /** Evento con lo indispensable; lo demas se agrega con los {@code con...}. */
    public static EventoDeAuditoria nuevo(String accion, String entidad, ResultadoDeAuditoria resultado,
            OrigenDeAuditoria origen, Instant creadoEn) {
        return new EventoDeAuditoria(null, accion, entidad, null, null, null, resultado, origen,
                null, null, null, null, creadoEn);
    }

    public EventoDeAuditoria porUsuario(UUID quien) {
        return new EventoDeAuditoria(quien, accion, entidad, entidadId, negocioId, permisoUsado,
                resultado, origen, ip, userAgent, datosAntes, datosDespues, creadoEn);
    }

    public EventoDeAuditoria sobre(UUID idDeLaEntidad) {
        return new EventoDeAuditoria(usuarioId, accion, entidad, idDeLaEntidad, negocioId, permisoUsado,
                resultado, origen, ip, userAgent, datosAntes, datosDespues, creadoEn);
    }

    public EventoDeAuditoria delNegocio(UUID negocio) {
        return new EventoDeAuditoria(usuarioId, accion, entidad, entidadId, negocio, permisoUsado,
                resultado, origen, ip, userAgent, datosAntes, datosDespues, creadoEn);
    }

    public EventoDeAuditoria conPermiso(PermisoUsado permiso) {
        return new EventoDeAuditoria(usuarioId, accion, entidad, entidadId, negocioId, permiso,
                resultado, origen, ip, userAgent, datosAntes, datosDespues, creadoEn);
    }

    public EventoDeAuditoria desde(String direccionIp, String agente) {
        return new EventoDeAuditoria(usuarioId, accion, entidad, entidadId, negocioId, permisoUsado,
                resultado, origen, direccionIp, agente, datosAntes, datosDespues, creadoEn);
    }

    public EventoDeAuditoria conDatos(Map<String, Object> antes, Map<String, Object> despues) {
        return new EventoDeAuditoria(usuarioId, accion, entidad, entidadId, negocioId, permisoUsado,
                resultado, origen, ip, userAgent, antes, despues, creadoEn);
    }

    private static String obligatorio(String texto, String mensaje) {
        if (texto == null || texto.isBlank()) {
            throw new IllegalArgumentException(mensaje);
        }
        return texto.trim();
    }

    private static String recortar(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        // Primero se sanea el texto completo (un token cortado a medias ya no tendría su forma) y luego se recorta.
        String limpio = SaneadorDeDatosAuditados.sanearTexto(texto.trim());
        return limpio.length() <= LARGO_MAXIMO_USER_AGENT
                ? limpio : limpio.substring(0, LARGO_MAXIMO_USER_AGENT);
    }

    /**
     * Acepta solo lo que parece una IPv4 o IPv6 (digitos, hex, puntos y dos puntos). Se guarda
     * como direccion de red y un valor raro haria fallar la escritura, o sea, cancelaria la operacion.
     */
    private static String ipValida(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String limpia = texto.trim();
        boolean formaPosible = limpia.length() <= LARGO_MAXIMO_IP
                && limpia.matches("[0-9a-fA-F:.]+")
                && (limpia.contains(".") || limpia.contains(":"));
        if (!formaPosible) {
            throw new IllegalArgumentException("La IP de la auditoria no tiene forma de direccion");
        }
        return limpia;
    }
}
