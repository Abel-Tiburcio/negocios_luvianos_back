package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.Articulo;

/** Puerto de salida de los artículos. Exige la transacción del negocio (RLS por negocio activo). */
public interface RepositorioArticulos {

    /**
     * Guarda un artículo nuevo.
     *
     * @throws mx.rutaluvianos.catalogo.domain.error.SkuRepetido si otro artículo del negocio ya tiene ese SKU
     */
    void guardar(Articulo articulo);

    /** El artículo, si es del negocio activo de la transacción. */
    Optional<Articulo> buscar(UUID articuloId);

    /** Los artículos de un producto, en una sola consulta. */
    List<Articulo> listarDeProducto(UUID productoId);

    /** Los artículos de varios productos, en una sola consulta (el listado no hace una consulta por producto). */
    List<Articulo> listarDeProductos(Collection<UUID> productoIds);

    /**
     * Guarda los cambios y devuelve el artículo como quedó (con su versión nueva).
     *
     * @throws mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada si otra persona lo cambió a la vez
     * @throws mx.rutaluvianos.catalogo.domain.error.SkuRepetido           si otro artículo del negocio ya tiene ese SKU
     */
    Articulo actualizar(Articulo articulo);

    /** {@code true} si otro artículo (no {@code exceptoId}) del negocio ya usa ese SKU (sin distinguir mayúsculas). */
    boolean existeSku(UUID negocioId, String sku, UUID exceptoId);

    /** Las unidades en stock de TODOS los artículos del negocio (de cualquier producto, también pausado). */
    long sumarUnidadesDelNegocio(UUID negocioId);

    /** {@code true} si algún artículo del producto tiene stock mayor a 0. */
    boolean hayStock(UUID productoId);
}
