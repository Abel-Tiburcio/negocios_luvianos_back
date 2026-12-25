package mx.rutaluvianos.catalogo.domain.valor;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Un renglón de la solicitud de reserva TAL COMO LLEGA: el artículo y una cantidad que todavía puede ser cualquier número
 * (decimal, negativo, enorme). {@code PoliticaDeReservas} lo convierte en un {@link RenglonDeReserva} o lo rechaza con 400.
 */
public record RenglonSolicitado(UUID articuloId, BigDecimal cantidad) {
}
