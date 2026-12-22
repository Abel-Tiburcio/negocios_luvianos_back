package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.time.Instant;
import java.util.List;

/** {@code GET /v1/admin/categorias} (v1): el árbol completo, con el estado de apertura y la versión de cada cosa. */
public record ArbolAdminRespuesta(List<CategoriaAdmin> categorias) {

    public record CategoriaAdmin(String id, String padreId, String nombre, String estadoApertura, long version,
            Instant creadoEn, Instant actualizadoEn, List<AtributoAdmin> atributos, List<CategoriaAdmin> hijas) {
    }

    public record AtributoAdmin(String id, String categoriaId, String nombre, String nivel, boolean obligatorio,
            boolean visibleEnFiltro, long version, boolean heredado) {
    }
}
