package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.time.Instant;
import java.util.UUID;

/** Un producto en la API v1. Respuesta mínima: nunca lleva costo ni datos de otros negocios. */
public record ProductoRespuesta(UUID id, UUID negocioId, String nombre, String descripcion,
        String estado, Instant creadoEn) {
}
