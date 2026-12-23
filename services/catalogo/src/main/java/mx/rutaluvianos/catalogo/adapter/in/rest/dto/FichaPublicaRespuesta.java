package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

/** La ficha pública (docs/87 N21): solo estos campos. Sin teléfono, dueño, estado, motivos ni versión. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FichaPublicaRespuesta(UUID id, String nombreComercial, String descripcion, String logoUrl,
        Categoria categoria, UUID municipioId) {

    public record Categoria(UUID id, String nombre) {
    }
}
