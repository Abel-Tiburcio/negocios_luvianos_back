package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.util.UUID;

/** Cuerpo de {@code POST /v1/admin/negocios/{id}/categorias-autorizadas}: la categoría cerrada y su evidencia. */
public record SolicitudDeCategoriaAutorizadaRest(UUID categoriaId, String evidencia) {
}
