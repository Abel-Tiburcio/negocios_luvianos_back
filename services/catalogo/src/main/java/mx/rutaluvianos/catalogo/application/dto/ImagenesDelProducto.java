package mx.rutaluvianos.catalogo.application.dto;

import java.util.List;
import java.util.Objects;

import mx.rutaluvianos.catalogo.domain.modelo.ImagenProducto;

/**
 * Las fotos de un producto por orden, con la versión del producto que hay que mandar para reordenarlas. Cada cambio de fotos
 * (subir, borrar, reordenar, marcar la principal) sube esa versión: quien leyó antes recibe 409 en vez de pisar el trabajo de otro.
 */
public record ImagenesDelProducto(long versionDelProducto, List<ImagenProducto> imagenes) {

    public ImagenesDelProducto {
        Objects.requireNonNull(imagenes, "Faltan las fotos");
        imagenes = List.copyOf(imagenes);
    }
}
