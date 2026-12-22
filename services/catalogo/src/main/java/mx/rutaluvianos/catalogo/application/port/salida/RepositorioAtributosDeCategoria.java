package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;

/** Puerto de salida de los atributos de categoría (globales: sin negocio). */
public interface RepositorioAtributosDeCategoria {

    Optional<AtributoDeCategoria> buscar(UUID id);

    /** Todos, en una sola consulta. */
    List<AtributoDeCategoria> listarTodos();

    /** Los atributos propios de esas categorías, en una sola consulta. */
    List<AtributoDeCategoria> listarDe(Collection<UUID> categoriaIds);

    /** @throws mx.rutaluvianos.catalogo.domain.error.NombreRepetido si otro se la ganó con el mismo nombre */
    void guardar(AtributoDeCategoria atributo);

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada si alguien lo cambió a la vez
     * @throws mx.rutaluvianos.catalogo.domain.error.NombreRepetido         si otro se la ganó con el mismo nombre
     */
    AtributoDeCategoria actualizar(AtributoDeCategoria atributo);
}
