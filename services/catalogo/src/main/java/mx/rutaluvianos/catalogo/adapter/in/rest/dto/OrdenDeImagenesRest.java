package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.util.List;
import java.util.UUID;

/** El cuerpo de {@code PUT …/imagenes/orden}: los ids de TODAS las fotos en el orden nuevo y la versión del producto que se leyó. */
public record OrdenDeImagenesRest(List<UUID> orden, Long version) {
}
