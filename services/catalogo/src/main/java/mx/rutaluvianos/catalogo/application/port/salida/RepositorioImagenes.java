package mx.rutaluvianos.catalogo.application.port.salida;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.ImagenProducto;

/**
 * Puerto de salida de las fotos de los productos. La base hace valer el orden único y la única principal por producto; este
 * puerto las escribe en el orden que ella acepta. Exige la transacción del negocio (RLS por negocio activo); la lectura de la
 * ficha pública corre en la transacción pública, donde la base solo deja ver las fotos de productos publicados.
 */
public interface RepositorioImagenes {

    /** Guarda una foto nueva. */
    void guardar(ImagenProducto imagen);

    /** La foto, si es del negocio activo de la transacción. */
    Optional<ImagenProducto> buscar(UUID imagenId);

    /** Las fotos del producto por orden (1 a n). Una sola consulta; lo que la base deje ver en la transacción en curso. */
    List<ImagenProducto> listarDeProducto(UUID productoId);

    /** Borra una foto y vuelve a numerar las que quedan de 1 a n; la principal borrada la releva la siguiente por orden. */
    void borrarYRenumerar(UUID productoId, UUID imagenId);

    /**
     * Deja las fotos del producto en {@code ordenNuevo} (todas, de 1 a n) y {@code principalId} como la única principal. La base
     * valida el resultado al confirmar. Devuelve las fotos como quedaron, por orden.
     */
    List<ImagenProducto> reordenar(UUID productoId, List<UUID> ordenNuevo, UUID principalId, Instant ahora);
}
