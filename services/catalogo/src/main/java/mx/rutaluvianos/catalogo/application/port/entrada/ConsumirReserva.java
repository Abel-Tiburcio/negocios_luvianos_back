package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeServicio;
import mx.rutaluvianos.catalogo.domain.modelo.Reserva;

/**
 * Descuenta de verdad lo reservado cuando el pedido se paga (docs/94 RV11 a RV13, RV15, RV22): baja {@code stock} y
 * {@code stock_reservado} lo mismo y recalcula {@code AGOTADO}. Idempotente. Se permite aunque el negocio esté suspendido.
 */
public interface ConsumirReserva {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.ReservaNoEncontrada si no existe (404)
     * @throws mx.rutaluvianos.catalogo.domain.error.ReservaVencida      si ya pasó su hora de vencimiento (409)
     * @throws mx.rutaluvianos.catalogo.domain.error.ReservaLiberada     si ya se liberó (409)
     */
    Reserva ejecutar(ContextoDeServicio contexto, UUID reservaId);
}
