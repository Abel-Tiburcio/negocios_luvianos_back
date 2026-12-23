package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;

/** Cuerpo de {@code POST /v1/admin/categorias} (v1). Sin {@code padreId} es de nivel 1; sin estado, nace CERRADA. */
public record SolicitudDeCategoriaRest(String nombre, UUID padreId, EstadoDeApertura estadoApertura) {
}
