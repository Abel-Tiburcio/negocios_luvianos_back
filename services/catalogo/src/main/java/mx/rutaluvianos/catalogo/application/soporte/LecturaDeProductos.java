package mx.rutaluvianos.catalogo.application.soporte;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import mx.rutaluvianos.catalogo.application.dto.ProductoConArticulos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioArticulos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioAtributosDeCategoria;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioValoresDeAtributo;
import mx.rutaluvianos.catalogo.domain.modelo.Articulo;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.modelo.ValorDeAtributo;

/**
 * Lo que varios casos de uso leen igual: un producto completo (con artículos y valores: 3 consultas, no una por artículo) y los
 * atributos que aplican a una categoría (los suyos y los de su padre, que los hereda). Sin estado: solo funciones.
 */
public final class LecturaDeProductos {

    private LecturaDeProductos() {
    }

    /** El producto con sus artículos y sus valores de atributo (3 consultas). */
    public static ProductoConArticulos completo(RepositorioArticulos articulos, RepositorioValoresDeAtributo valores,
            Producto producto) {
        List<Articulo> deProducto = articulos.listarDeProducto(producto.id());
        return new ProductoConArticulos(producto, deProducto, valores.deProducto(producto.id()),
                valores.deArticulosDelProducto(producto.id()));
    }

    /** Los atributos que aplican a la categoría: los suyos y los de su padre. Vacío si no hay categoría. */
    public static List<AtributoDeCategoria> atributosAplicables(RepositorioCategorias categorias,
            RepositorioAtributosDeCategoria atributos, UUID categoriaId) {
        if (categoriaId == null) {
            return List.of();
        }
        Categoria categoria = categorias.buscar(categoriaId).orElse(null);
        if (categoria == null) {
            return List.of();
        }
        List<UUID> ids = categoria.padreId() == null ? List.of(categoria.id()) : List.of(categoria.id(), categoria.padreId());
        return atributos.listarDe(ids);
    }

    /** Los ids de atributo que ya tienen valor en el producto. */
    public static Set<UUID> idsConValor(List<ValorDeAtributo> valores) {
        return valores.stream().map(ValorDeAtributo::atributoId).collect(Collectors.toSet());
    }

    /** Por artículo, los ids de atributo que ya tienen valor. */
    public static Map<UUID, Set<UUID>> idsConValorPorArticulo(Map<UUID, List<ValorDeAtributo>> valoresPorArticulo) {
        Map<UUID, Set<UUID>> mapa = new HashMap<>();
        valoresPorArticulo.forEach((articuloId, valores) -> mapa.put(articuloId, idsConValor(valores)));
        return mapa;
    }
}
