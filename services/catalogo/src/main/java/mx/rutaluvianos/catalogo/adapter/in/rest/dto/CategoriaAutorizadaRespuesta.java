package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.time.Instant;
import java.util.UUID;

/** Una categoría cerrada autorizada a un negocio. */
public record CategoriaAutorizadaRespuesta(UUID id, UUID negocioId, UUID categoriaId, String evidencia,
        UUID autorizadoPor, Instant autorizadoEn) {
}
