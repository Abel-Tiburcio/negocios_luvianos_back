package mx.rutaluvianos.catalogo.domain.evento;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.modelo.Reserva;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.RenglonDeReserva;

/**
 * Cómo se anotan en la auditoría las reservas (docs/84 R15; docs/94 RV1, RV10, RV12). Quien llamó no es una persona sino un
 * servicio: {@code usuario_id} queda vacío y el {@code sub} del token de servicio va en {@code servicio}, junto con el
 * {@code pedidoId} y las cantidades. Solo se anota lo que CAMBIÓ: repetir una llamada idempotente no deja otra fila.
 */
public final class EventosDeReserva {

    public static final String ENTIDAD = "reserva_stock";
    public static final String RESERVAR = "RESERVAR_STOCK";
    public static final String CONSUMIR = "CONSUMIR_RESERVA";
    public static final String LIBERAR = "LIBERAR_RESERVA";
    public static final String CADUCAR = "CADUCAR_RESERVA";

    private EventosDeReserva() {
    }

    /** Quién llamó y desde dónde (la IP y el agente pueden ser {@code null}). */
    public record Llamada(String servicio, String ip, String userAgent) {
    }

    public static EventoDeAuditoria reservada(Llamada llamada, Reserva reserva, Instant ahora) {
        return evento(RESERVAR, llamada, reserva, ahora, null, datos(llamada.servicio(), reserva, null));
    }

    /** {@code agotados}: los productos que se quedaron sin stock con este consumo (el sistema los pasa a {@code AGOTADO}). */
    public static EventoDeAuditoria consumida(Llamada llamada, Reserva antes, Reserva despues, Instant ahora,
            List<String> agotados) {
        Map<String, Object> resultado = datos(llamada.servicio(), despues, null);
        resultado.put("productosAgotados", List.copyOf(agotados));
        return evento(CONSUMIR, llamada, despues, ahora, datos(llamada.servicio(), antes, null), resultado);
    }

    public static EventoDeAuditoria liberada(Llamada llamada, Reserva antes, Reserva despues, Instant ahora) {
        return evento(LIBERAR, llamada, despues, ahora, datos(llamada.servicio(), antes, null), datos(llamada.servicio(), despues, null));
    }

    /** La tarea de caducidad liberó una reserva vencida: la hace el sistema, no un servicio. */
    public static EventoDeAuditoria caducada(Reserva antes, Reserva despues, Instant ahora) {
        return evento(CADUCAR, new Llamada("sistema", null, null), despues, ahora, datos("sistema", antes, null),
                datos("sistema", despues, "caducada"));
    }

    private static EventoDeAuditoria evento(String accion, Llamada llamada, Reserva reserva, Instant ahora,
            Map<String, Object> antes, Map<String, Object> despues) {
        return EventoDeAuditoria.nuevo(accion, ENTIDAD, ResultadoDeAuditoria.OK, OrigenDeAuditoria.SISTEMA, ahora)
                .sobre(reserva.id())
                .delNegocio(reserva.negocioId())
                .desde(llamada.ip(), llamada.userAgent())
                .conDatos(antes, despues);
    }

    private static Map<String, Object> datos(String servicio, Reserva reserva, String motivo) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("servicio", servicio);
        datos.put("pedidoId", reserva.pedidoId().toString());
        datos.put("estado", reserva.estado().name());
        datos.put("expiraEn", reserva.expiraEn().toString());
        if (motivo != null) {
            datos.put("motivo", motivo);
        }
        List<Map<String, Object>> renglones = new ArrayList<>();
        for (RenglonDeReserva renglon : reserva.renglones()) {
            Map<String, Object> fila = new LinkedHashMap<>();
            fila.put("articuloId", renglon.articuloId().toString());
            fila.put("cantidad", renglon.cantidad());
            renglones.add(fila);
        }
        datos.put("renglones", renglones);
        return datos;
    }
}
