package mx.rutaluvianos.catalogo.application.port.salida;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.ValorDeAtributo;

/**
 * Puerto de salida de los valores de atributo. Exige la transacción del negocio. Los valores solo se fijan (se agregan o
 * se cambian): no hay forma de borrarlos.
 */
public interface RepositorioValoresDeAtributo {

    /** Fija (agrega o cambia) los valores del producto: un valor por atributo. */
    void fijarDeProducto(UUID negocioId, UUID productoId, List<ValorDeAtributo> valores, Instant ahora);

    /** Fija (agrega o cambia) los valores del artículo: un valor por atributo. */
    void fijarDeArticulo(UUID negocioId, UUID articuloId, List<ValorDeAtributo> valores, Instant ahora);

    /** Los valores del producto mismo. */
    List<ValorDeAtributo> deProducto(UUID productoId);

    /** Los valores de todos los artículos de un producto, por artículo (una consulta). */
    Map<UUID, List<ValorDeAtributo>> deArticulosDelProducto(UUID productoId);
}
