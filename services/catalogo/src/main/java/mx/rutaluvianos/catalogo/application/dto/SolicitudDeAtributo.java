package mx.rutaluvianos.catalogo.application.dto;

import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.NivelDeAtributo;

/** Agregar un atributo a una categoría. {@code obligatorio} y {@code visibleEnFiltro} nulos = falso. */
public record SolicitudDeAtributo(UUID categoriaId, String nombre, NivelDeAtributo nivel, Boolean obligatorio,
        Boolean visibleEnFiltro) {
}
