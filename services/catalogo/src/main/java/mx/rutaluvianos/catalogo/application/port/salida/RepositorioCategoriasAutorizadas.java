package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.Set;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.CategoriaAutorizada;

/** Puerto de salida de las categorías cerradas autorizadas a un negocio. Exige la transacción de ese negocio. */
public interface RepositorioCategoriasAutorizadas {

    /** Los ids de las categorías autorizadas al negocio (una sola consulta). */
    Set<UUID> idsDe(UUID negocioId);

    boolean existe(UUID negocioId, UUID categoriaId);

    /** @throws mx.rutaluvianos.catalogo.domain.error.CategoriaYaAutorizada si otra se la ganó */
    void guardar(CategoriaAutorizada autorizada);
}
