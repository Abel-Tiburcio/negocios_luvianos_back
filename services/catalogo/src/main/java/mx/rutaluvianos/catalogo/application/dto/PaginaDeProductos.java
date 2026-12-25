package mx.rutaluvianos.catalogo.application.dto;

import java.util.List;

/** Una página de la búsqueda: {@code total} es de TODA la búsqueda (no de la página) y sale de la misma lectura que las tarjetas. */
public record PaginaDeProductos(long total, int pagina, int tamano, List<TarjetaDeProducto> productos) {

    public PaginaDeProductos {
        productos = List.copyOf(productos);
    }
}
