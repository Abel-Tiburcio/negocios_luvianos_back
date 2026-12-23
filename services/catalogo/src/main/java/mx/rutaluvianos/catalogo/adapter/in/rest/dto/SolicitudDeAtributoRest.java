package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import mx.rutaluvianos.catalogo.domain.estado.NivelDeAtributo;

/** Cuerpo de {@code POST /v1/admin/categorias/{id}/atributos} (v1). */
public record SolicitudDeAtributoRest(String nombre, NivelDeAtributo nivel, Boolean obligatorio,
        Boolean visibleEnFiltro) {
}
