package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.util.List;

import mx.rutaluvianos.catalogo.application.dto.ImagenesDelProducto;

/** Las fotos de un producto por orden y la versión del producto que hay que mandar para reordenarlas. */
public record ImagenesRespuesta(long version, List<ImagenRespuesta> imagenes) {

    public static ImagenesRespuesta de(ImagenesDelProducto fotos) {
        return new ImagenesRespuesta(fotos.versionDelProducto(), fotos.imagenes().stream().map(ImagenRespuesta::de).toList());
    }
}
