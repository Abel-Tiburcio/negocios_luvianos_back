package mx.rutaluvianos.catalogo.application.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.valor.RenglonSolicitado;

/**
 * Lo que {@code pedidos} pide apartar, tal como llega (sin validar): el pedido, los renglones y, si quiere, cuántos minutos
 * debe durar (un número cualquiera: lo valida la política) la reserva ({@code null} = lo de siempre).
 */
public record SolicitudDeReserva(UUID pedidoId, List<RenglonSolicitado> renglones, BigDecimal minutos) {
}
