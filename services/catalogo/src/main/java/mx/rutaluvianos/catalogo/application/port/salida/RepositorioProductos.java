package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.Producto;

/**
 * Puerto de salida de los productos. Toda consulta filtra por negocio <em>y además</em> la base aplica RLS por el negocio
 * activo de la transacción: dos candados distintos. Exige la transacción del negocio.
 */
public interface RepositorioProductos {

    /** Guarda un producto nuevo (siempre {@code BORRADOR}; el disparador de la base lo exige). */
    void guardar(Producto producto);

    /** El producto, si es del negocio activo de la transacción. */
    Optional<Producto> buscar(UUID productoId);

    /**
     * El producto tal como está AHORA en la base, sin lo que la transacción ya tenía en memoria: el disparador de disponibilidad
     * puede haber movido su estado y su versión al cambiar el stock de un artículo.
     */
    Optional<Producto> releer(UUID productoId);

    /**
     * Guarda los cambios y devuelve el producto como quedó (con su versión nueva).
     *
     * @throws mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada si otra persona lo cambió a la vez
     */
    Producto actualizar(Producto producto);

    /** Los productos de ese negocio, del más nuevo al más viejo, hasta {@code maximo}. */
    List<Producto> listarDelNegocio(UUID negocioId, int maximo);

    /** Cuántos productos tiene el negocio, en cualquier estado (los pausados y los agotados también cuentan para el plan). */
    long contarDelNegocio(UUID negocioId);

    /**
     * Sube la versión del producto (y su fecha de cambio) porque cambiaron sus fotos, y devuelve el producto como quedó. Si se pasa
     * {@code versionEsperada} y no es la actual, nada cambia.
     *
     * @throws mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada si otra persona cambió el producto antes
     */
    Producto registrarCambioDeFotos(UUID productoId, Long versionEsperada, java.time.Instant ahora);
}
