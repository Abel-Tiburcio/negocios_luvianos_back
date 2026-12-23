package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.AjusteDeStock;
import mx.rutaluvianos.catalogo.application.dto.CambiosDeArticulo;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.DatosDeArticuloNuevo;
import mx.rutaluvianos.catalogo.domain.modelo.Articulo;

/**
 * Lo que el dueño o el encargado hacen con los artículos (docs/84 §5.2; docs/88 P4, P5, P11, P15 a P18, P20, P25). Misma regla
 * que {@link AdministrarProductos}: el rol en ese negocio primero, el rastro siempre. El stock solo cambia por
 * {@link #ajustarStock} (con motivo y versión) y lo reservado nunca lo toca este paso.
 */
public interface AdministrarArticulos {

    /** Un artículo nuevo en un producto del negocio (el negocio debe estar {@code ACTIVO}, y las unidades caber en el plan). */
    Articulo crear(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, DatosDeArticuloNuevo datos);

    /** Cambia lo que se manda: SKU, nombre, precio, costo, unidad de venta y atributos. El stock no. */
    Articulo editar(ContextoDeLlamada contexto, UUID negocioId, UUID articuloId, CambiosDeArticulo cambios, Long version);

    /**
     * Deja el stock en {@code ajuste.stock()} con un motivo. Exige la versión que se leyó: dos ajustes a la vez no se pisan (el
     * segundo recibe 409). El producto pasa solo a {@code AGOTADO} si se queda sin unidades, y vuelve a {@code ACTIVO} si hay.
     */
    Articulo ajustarStock(ContextoDeLlamada contexto, UUID negocioId, UUID articuloId, AjusteDeStock ajuste);
}
