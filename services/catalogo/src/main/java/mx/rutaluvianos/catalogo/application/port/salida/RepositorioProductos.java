package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.Producto;

/**
 * Puerto de salida de los productos. Toda consulta filtra por {@code negocioId} <em>y además</em> la
 * base aplica RLS por el negocio activo de la transacción: dos candados distintos.
 */
public interface RepositorioProductos {

    /** Guarda un producto nuevo (siempre dentro de una transacción de negocio). */
    void guardar(Producto producto);

    /** Los productos de ese negocio, del más nuevo al más viejo, hasta {@code maximo}. */
    List<Producto> listarDelNegocio(UUID negocioId, int maximo);
}
