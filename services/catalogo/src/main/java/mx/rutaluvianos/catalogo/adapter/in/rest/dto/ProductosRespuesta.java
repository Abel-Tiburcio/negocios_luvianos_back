package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.util.List;

import mx.rutaluvianos.catalogo.application.dto.ListadoDeProductos;

/** Lista de productos propios de un negocio con el contador del plan («12 de 40»). */
public record ProductosRespuesta(List<ProductoRespuesta> productos, ContadorRespuesta contador) {

    /** Un límite nulo es «sin límite»; con {@code planConfigurado} en falso el admin todavía no lo cargó. */
    public record ContadorRespuesta(long productos, Integer limiteProductos, long unidades, Integer limiteUnidades,
            boolean planConfigurado) {
    }

    public static ProductosRespuesta de(ListadoDeProductos listado) {
        var c = listado.contador();
        return new ProductosRespuesta(listado.productos().stream().map(p -> ProductoRespuesta.de(p, false)).toList(),
                new ContadorRespuesta(c.productos(), c.maxProductos(), c.unidades(), c.maxUnidades(), c.planConfigurado()));
    }
}
