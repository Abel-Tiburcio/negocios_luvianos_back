package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import mx.rutaluvianos.catalogo.domain.modelo.Reserva;

/** Una reserva en la API interna (snake_case): su id, el pedido, el negocio, el estado, cuándo vence y sus renglones. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record ReservaRespuesta(UUID id, UUID pedidoId, UUID negocioId, String estado, Instant creadaEn, Instant expiraEn,
        List<RenglonRespuesta> renglones) {

    public static ReservaRespuesta de(Reserva reserva) {
        return new ReservaRespuesta(reserva.id(), reserva.pedidoId(), reserva.negocioId(), reserva.estado().name(),
                reserva.creadaEn(), reserva.expiraEn(),
                reserva.renglones().stream().map(r -> new RenglonRespuesta(r.articuloId(), r.cantidad())).toList());
    }

    /** Un renglón de la reserva. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record RenglonRespuesta(UUID articuloId, int cantidad) {
    }
}
