package mx.rutaluvianos.catalogo.application.dto;

import java.util.List;

/** Los productos del negocio (hasta el tope del listado) con el contador del plan. */
public record ListadoDeProductos(List<ProductoConArticulos> productos, ContadorDelPlan contador) {

    public ListadoDeProductos {
        productos = List.copyOf(productos);
    }
}
