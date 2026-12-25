package mx.rutaluvianos.catalogo.application.port.entrada;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeServicio;
import mx.rutaluvianos.catalogo.application.dto.ResultadoDeReserva;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeReserva;

/**
 * Aparta unidades de uno o varios artículos de UN negocio para un pedido (docs/84 §5.4; docs/94 RV1 a RV9). Todo o nada, en una
 * transacción con su auditoría, e idempotente por pedido: la misma llamada repetida devuelve la misma reserva.
 */
public interface ReservarStock {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida si la solicitud no es válida (400)
     * @throws mx.rutaluvianos.catalogo.domain.error.ArticuloNoEncontrado        si un artículo no existe (404)
     * @throws mx.rutaluvianos.catalogo.domain.error.ArticuloNoDisponible        si el negocio o el producto no están activos (409)
     * @throws mx.rutaluvianos.catalogo.domain.error.StockInsuficiente           si lo disponible no alcanza (409)
     * @throws mx.rutaluvianos.catalogo.domain.error.ReservaEnConflicto          si el pedido ya tiene otra reserva distinta (409)
     * @throws mx.rutaluvianos.catalogo.domain.error.ReservaLiberada             si la reserva de ese pedido ya se liberó (409)
     */
    ResultadoDeReserva ejecutar(ContextoDeServicio contexto, SolicitudDeReserva solicitud);
}
