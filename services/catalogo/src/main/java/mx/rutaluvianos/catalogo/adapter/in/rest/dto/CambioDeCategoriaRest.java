package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;

/** Cuerpo de {@code PUT /v1/admin/categorias/{id}} (v1). {@code version} es obligatoria; lo que no se manda no cambia. */
public record CambioDeCategoriaRest(String nombre, EstadoDeApertura estadoApertura, Long version) {
}
