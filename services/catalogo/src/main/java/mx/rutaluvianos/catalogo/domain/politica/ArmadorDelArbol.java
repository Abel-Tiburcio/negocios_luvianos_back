package mx.rutaluvianos.catalogo.domain.politica;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.valor.NodoDelArbol;

/**
 * Arma el árbol de 2 niveles a partir de las categorías y atributos sueltos.
 *
 * <p>{@link #publico}: solo las categorías {@code ABIERTA} <strong>cuyo padre también lo es</strong>; las cerradas y
 * las prohibidas no aparecen ni por su nombre ni dentro de otra (docs/86 K2). Si un padre se cierra, sus hijas
 * dejan de verse aunque sigan abiertas (lo más seguro). {@link #completo}: todo, para el admin.</p>
 *
 * <p>Cada hija trae primero los atributos que hereda de su padre y luego los suyos. El orden es estable: por
 * nombre normalizado y luego por identificador.</p>
 */
public final class ArmadorDelArbol {

    private static final Comparator<Categoria> ORDEN_DE_CATEGORIAS =
            Comparator.comparing((Categoria c) -> c.nombre().normalizado()).thenComparing(Categoria::id);
    private static final Comparator<AtributoDeCategoria> ORDEN_DE_ATRIBUTOS =
            Comparator.comparing((AtributoDeCategoria a) -> a.nombre().normalizado()).thenComparing(AtributoDeCategoria::id);

    private ArmadorDelArbol() {
    }

    public static List<NodoDelArbol> publico(List<Categoria> categorias, List<AtributoDeCategoria> atributos) {
        return armar(categorias, atributos, c -> c.estado() == EstadoDeApertura.ABIERTA);
    }

    public static List<NodoDelArbol> completo(List<Categoria> categorias, List<AtributoDeCategoria> atributos) {
        return armar(categorias, atributos, c -> true);
    }

    private static List<NodoDelArbol> armar(List<Categoria> categorias, List<AtributoDeCategoria> atributos,
            Predicate<Categoria> visible) {
        Map<UUID, List<AtributoDeCategoria>> atributosPorCategoria = new HashMap<>();
        for (AtributoDeCategoria atributo : atributos) {
            atributosPorCategoria.computeIfAbsent(atributo.categoriaId(), k -> new java.util.ArrayList<>()).add(atributo);
        }
        Map<UUID, List<Categoria>> hijasPorPadre = new HashMap<>();
        for (Categoria categoria : categorias) {
            if (!categoria.esRaiz() && visible.test(categoria)) {
                hijasPorPadre.computeIfAbsent(categoria.padreId(), k -> new java.util.ArrayList<>()).add(categoria);
            }
        }
        return categorias.stream()
                .filter(Categoria::esRaiz)
                .filter(visible)
                .sorted(ORDEN_DE_CATEGORIAS)
                .map(raiz -> {
                    List<AtributoDeCategoria> propiosDeLaRaiz = ordenados(atributosPorCategoria.get(raiz.id()));
                    List<NodoDelArbol> hijas = hijasPorPadre.getOrDefault(raiz.id(), List.of()).stream()
                            .sorted(ORDEN_DE_CATEGORIAS)
                            .map(hija -> new NodoDelArbol(hija, ordenados(atributosPorCategoria.get(hija.id())),
                                    propiosDeLaRaiz, List.of()))
                            .toList();
                    return new NodoDelArbol(raiz, propiosDeLaRaiz, List.of(), hijas);
                })
                .toList();
    }

    private static List<AtributoDeCategoria> ordenados(List<AtributoDeCategoria> atributos) {
        return atributos == null ? List.of() : atributos.stream().sorted(ORDEN_DE_ATRIBUTOS).toList();
    }
}
