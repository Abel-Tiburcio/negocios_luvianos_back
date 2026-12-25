package mx.rutaluvianos.catalogo.application.dto;

import java.util.List;
import java.util.Objects;

import mx.rutaluvianos.catalogo.domain.modelo.Articulo;
import mx.rutaluvianos.catalogo.domain.modelo.ImagenProducto;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;

/** La ficha pública de un producto: sus datos, sus artículos y sus fotos. El costo y lo interno no salen de aquí. */
public record FichaPublicaDeProducto(Producto producto, List<Articulo> articulos, List<ImagenProducto> imagenes) {

    public FichaPublicaDeProducto {
        Objects.requireNonNull(producto, "Falta el producto");
        articulos = List.copyOf(articulos);
        imagenes = List.copyOf(imagenes);
    }
}
