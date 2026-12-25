package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.ImagenesDelProducto;
import mx.rutaluvianos.catalogo.domain.modelo.ImagenProducto;

/**
 * Lo que el dueño o el encargado hacen con las fotos de un producto (docs/84 §5.2; docs/90 F1 a F17, F21 a F25). Misma regla que
 * los demás casos: el rol en ese negocio primero (403 idéntico exista o no), el rastro siempre, y la base decide al final. Todo lo
 * que cambia fotos toma el candado del negocio: dos subidas a la vez no pasan las dos por el último lugar ni repiten el orden.
 */
public interface AdministrarImagenes {

    /**
     * Sube una foto: la recompone en tres WebP sin metadatos, comprueba el plan y el tope de 5 y la deja al final de la fila (la
     * primera es la principal). Solo un negocio {@code ACTIVO} sube fotos.
     */
    ImagenProducto subir(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, byte[] contenido);

    /** Las fotos del producto por orden, con la versión del producto. Cualquier rol del negocio puede leerlas. */
    ImagenesDelProducto listar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId);

    /** Borra la foto y sus tres archivos. Se permite aunque sea la única o el negocio esté suspendido. */
    ImagenesDelProducto borrar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, UUID imagenId);

    /** Deja las fotos en el orden pedido (todas, cada una una vez). Exige la versión del producto que se leyó. */
    ImagenesDelProducto reordenar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, List<UUID> orden, Long version);

    /** Marca la foto como la única principal (las demás dejan de serlo); el orden no cambia. {@code version} es opcional. */
    ImagenesDelProducto marcarPrincipal(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, UUID imagenId, Long version);
}
