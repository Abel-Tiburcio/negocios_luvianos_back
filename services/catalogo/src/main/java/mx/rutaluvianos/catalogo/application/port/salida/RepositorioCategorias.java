package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.Categoria;

/**
 * Puerto de salida de las categorías (globales: sin negocio). Exige una transacción abierta; las escrituras, además,
 * la de {@link TransaccionDeAdministracion}.
 */
public interface RepositorioCategorias {

    Optional<Categoria> buscar(UUID id);

    /** Todas, de cualquier estado, en una sola consulta. */
    List<Categoria> listarTodas();

    /** Las hijas directas de {@code padreId}. */
    List<Categoria> listarHijas(UUID padreId);

    /**
     * {@code true} si ya hay otra categoría con ese nombre normalizado bajo ese padre.
     *
     * @param padreId {@code null} para las de nivel 1
     * @param exceptoId la que se está cambiando (no choca consigo misma); {@code null} si es nueva
     */
    boolean existeNombre(UUID padreId, String nombreNormalizado, UUID exceptoId);

    /** @throws mx.rutaluvianos.catalogo.domain.error.NombreRepetido si otra se la ganó con el mismo nombre */
    void guardar(Categoria categoria);

    /**
     * Guarda el cambio y devuelve la categoría como quedó (con su versión nueva).
     *
     * @throws mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada si alguien la cambió a la vez
     * @throws mx.rutaluvianos.catalogo.domain.error.NombreRepetido         si otra se la ganó con el mismo nombre
     */
    Categoria actualizar(Categoria categoria);
}
