package mx.rutaluvianos.catalogo.application.port.salida;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.instantanea.ArticuloParaReservar;

/**
 * Puerto de salida de lo que las reservas mueven del artículo: lo apartado y el stock. Exige la transacción de servicio. Todo
 * candado se toma <strong>en orden fijo por identificador</strong> (artículos y luego productos) para que dos pedidos con los
 * mismos artículos en orden distinto no se interbloqueen (docs/94 RV7).
 */
public interface InventarioDeReservas {

    /**
     * Toma el candado de los artículos que existan, ordenados por identificador, y los devuelve con su estado y su stock tal
     * como están ahora. Los que no existen no aparecen.
     */
    List<ArticuloParaReservar> bloquearArticulos(Collection<UUID> articuloIds);

    /** Toma el candado de los productos, ordenados por identificador. */
    void bloquearProductos(Collection<UUID> productoIds);

    /**
     * Aparta {@code cantidad} unidades más ({@code stock_reservado} sube).
     *
     * @throws mx.rutaluvianos.catalogo.domain.error.StockInsuficiente si ya no alcanza (la base lo impide aunque el caso lo olvide)
     */
    void apartar(UUID articuloId, int cantidad, Instant ahora);

    /** Suelta {@code cantidad} unidades apartadas ({@code stock_reservado} baja; nunca por debajo de 0). */
    void soltar(UUID articuloId, int cantidad, Instant ahora);

    /** Descuenta de verdad: {@code stock} y {@code stock_reservado} bajan lo mismo (nunca por debajo de 0). */
    void descontar(UUID articuloId, int cantidad, Instant ahora);

    /** De estos productos, los que están {@code AGOTADO} AHORA (el sistema los pasa a ese estado al quedarse sin stock). */
    List<UUID> productosAgotados(Collection<UUID> productoIds);
}
