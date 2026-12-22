package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.util.List;

/** Lista de productos propios de un negocio (v1). */
public record ProductosRespuesta(List<ProductoRespuesta> productos) {
}
