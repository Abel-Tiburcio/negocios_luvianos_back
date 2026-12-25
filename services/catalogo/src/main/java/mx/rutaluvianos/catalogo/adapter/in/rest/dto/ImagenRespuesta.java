package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;

import mx.rutaluvianos.catalogo.domain.modelo.ImagenProducto;

/**
 * Una foto en la API v1: sus tres rutas RELATIVAS (el archivo se pide a {@code GET /v1/catalogo/imagenes/<ruta>}). Nunca lleva
 * la ruta de un original (no se guarda) ni el nombre con que se subió el archivo (se ignora).
 */
public record ImagenRespuesta(UUID id, UUID productoId, int orden, boolean principal,
        @JsonProperty("ruta_200") String ruta200, @JsonProperty("ruta_600") String ruta600,
        @JsonProperty("ruta_1200") String ruta1200, Instant creadoEn) {

    public static ImagenRespuesta de(ImagenProducto i) {
        return new ImagenRespuesta(i.id(), i.productoId(), i.orden(), i.principal(), i.ruta200(), i.ruta600(), i.ruta1200(),
                i.creadoEn());
    }
}
