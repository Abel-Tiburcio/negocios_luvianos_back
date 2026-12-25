package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeServicio;
import mx.rutaluvianos.catalogo.domain.modelo.Reserva;

/**
 * Devuelve las unidades apartadas cuando el pedido se cancela (docs/94 RV14, RV16, RV22). Idempotente. Un pedido pagado no se
 * destruye: una reserva consumida es 409. Se permite aunque el negocio esté suspendido.
 */
public interface LiberarReserva {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.ReservaNoEncontrada si no existe (404)
     * @throws mx.rutaluvianos.catalogo.domain.error.ReservaConsumida    si ya se consumió (409)
     */
    Reserva ejecutar(ContextoDeServicio contexto, UUID reservaId);
}
