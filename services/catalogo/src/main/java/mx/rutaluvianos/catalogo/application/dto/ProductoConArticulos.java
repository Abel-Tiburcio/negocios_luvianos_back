package mx.rutaluvianos.catalogo.application.dto;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.Articulo;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.modelo.ValorDeAtributo;

/**
 * Un producto con sus artículos y, si se cargaron, sus valores de atributo. {@code valoresDelProducto} y
 * {@code valoresPorArticulo} van vacíos en el listado (que se resuelve en 3 consultas).
 */
public record ProductoConArticulos(Producto producto, List<Articulo> articulos, List<ValorDeAtributo> valoresDelProducto,
        Map<UUID, List<ValorDeAtributo>> valoresPorArticulo) {

    public ProductoConArticulos {
        Objects.requireNonNull(producto, "El producto es obligatorio");
        articulos = List.copyOf(articulos);
        valoresDelProducto = List.copyOf(valoresDelProducto);
        valoresPorArticulo = Map.copyOf(valoresPorArticulo);
    }

    public static ProductoConArticulos sinValores(Producto producto, List<Articulo> articulos) {
        return new ProductoConArticulos(producto, articulos, List.of(), Map.of());
    }
}
