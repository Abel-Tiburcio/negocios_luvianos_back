package mx.rutaluvianos.catalogo.domain.valor;

import java.util.List;

import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;

/**
 * Una categoría con lo que le toca ver: sus atributos propios, los que hereda de su padre y sus hijas.
 * Las listas son de solo lectura.
 */
public record NodoDelArbol(Categoria categoria, List<AtributoDeCategoria> propios,
        List<AtributoDeCategoria> heredados, List<NodoDelArbol> hijas) {

    public NodoDelArbol {
        propios = List.copyOf(propios);
        heredados = List.copyOf(heredados);
        hijas = List.copyOf(hijas);
    }
}
