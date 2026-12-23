package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.util.List;

/**
 * {@code GET /v1/catalogo/categorias} (v1): el árbol de categorías ABIERTAS. Lo público lleva solo lo que el cliente
 * necesita para elegir y filtrar: nada de versiones, fechas, estado de apertura ni datos de quien administra.
 */
public record ArbolPublicoRespuesta(List<CategoriaPublica> categorias) {

    /** Una categoría abierta. {@code atributos} trae primero los heredados del padre y luego los propios. */
    public record CategoriaPublica(String id, String nombre, List<AtributoPublico> atributos,
            List<CategoriaPublica> hijas) {
    }

    /** Un atributo que pide la categoría. */
    public record AtributoPublico(String nombre, String nivel, boolean obligatorio, boolean visibleEnFiltro,
            boolean heredado) {
    }
}
