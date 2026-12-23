package mx.rutaluvianos.catalogo.domain.politica;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.ProductoNoPublicable;
import mx.rutaluvianos.catalogo.domain.modelo.Articulo;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.estado.EstadoProducto;
import mx.rutaluvianos.catalogo.domain.estado.NivelDeAtributo;

/**
 * Qué debe tener un producto para publicarse, {@code BORRADOR → ACTIVO} (docs/84 R3; docs/05 §4; docs/88 P6, P7, P9). Como
 * borrador se guarda incompleto; para publicar se exige, y el 400 dice <strong>todo</strong> lo que falta:
 * <ul>
 *   <li>peso, las tres medidas y la categoría;</li>
 *   <li>cada atributo obligatorio de la categoría (y el de su padre), nombrado: los de nivel producto con valor en el
 *       producto, los de nivel artículo con valor en TODOS los artículos;</li>
 *   <li>al menos un artículo con precio y con stock (un precio siempre lo tiene; el stock debe ser mayor a 0 en alguno).</li>
 * </ul>
 */
public final class PoliticaDePublicacion {

    private PoliticaDePublicacion() {
    }

    /**
     * Un producto que ya salió de borrador (ACTIVO, AGOTADO o PAUSADO, que puede volver a ACTIVO) no recibe ni conserva un artículo sin
     * los atributos obligatorios de nivel artículo de su categoría: es 400 y los nombra. En BORRADOR todavía no se exigen.
     */
    public static void exigirAtributosDelArticulo(Producto producto, List<AtributoDeCategoria> atributosDeLaCategoria,
            Set<UUID> conValorElArticulo) {
        if (producto.estado() == EstadoProducto.BORRADOR) {
            return;
        }
        List<String> faltan = atributosDeLaCategoria.stream()
                .filter(a -> a.obligatorio() && a.nivel() == NivelDeAtributo.ARTICULO && !conValorElArticulo.contains(a.id()))
                .map(a -> "el atributo «%s» en el artículo".formatted(a.nombre().texto()))
                .toList();
        if (!faltan.isEmpty()) {
            throw new ProductoNoPublicable(faltan);
        }
    }

    /**
     * @param atributosDeLaCategoria     los atributos que aplican a la categoría del producto (la suya y la de su padre)
     * @param conValorDelProducto        ids de atributo con valor en el producto
     * @param conValorPorArticulo        por id de artículo, los ids de atributo con valor en ese artículo
     * @param exigirStock                {@code true} al publicar (hace falta un artículo con stock); {@code false} al editar un
     *                                   producto ya publicado, que puede estar agotado o pausado
     * @throws ProductoNoPublicable con todo lo que falta, si falta algo
     */
    public static void exigirPublicable(Producto producto, List<Articulo> articulos,
            List<AtributoDeCategoria> atributosDeLaCategoria, Set<UUID> conValorDelProducto,
            Map<UUID, Set<UUID>> conValorPorArticulo, boolean exigirStock) {
        List<String> faltan = new ArrayList<>(producto.faltantesDeLaFicha());
        if (producto.categoriaId() != null) {
            for (AtributoDeCategoria atributo : atributosDeLaCategoria) {
                if (!atributo.obligatorio()) {
                    continue;
                }
                boolean completo = atributo.nivel() == NivelDeAtributo.PRODUCTO
                        ? conValorDelProducto.contains(atributo.id())
                        : !articulos.isEmpty() && articulos.stream().allMatch(
                                a -> conValorPorArticulo.getOrDefault(a.id(), Set.of()).contains(atributo.id()));
                if (!completo) {
                    faltan.add("el atributo «%s»%s".formatted(atributo.nombre().texto(),
                            atributo.nivel() == NivelDeAtributo.ARTICULO ? " en todos los artículos" : ""));
                }
            }
        }
        if (exigirStock && articulos.stream().noneMatch(a -> a.stock() > 0)) {
            faltan.add("al menos un artículo con precio y stock");
        }
        if (!faltan.isEmpty()) {
            throw new ProductoNoPublicable(faltan);
        }
    }
}
