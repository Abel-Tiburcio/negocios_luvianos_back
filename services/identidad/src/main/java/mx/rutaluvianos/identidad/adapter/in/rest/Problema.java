package mx.rutaluvianos.identidad.adapter.in.rest;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Cuerpo de error RFC 7807 ({@code application/problem+json}, docs/59 §2).
 *
 * <p>{@code type} identifica el tipo de problema, {@code title} lo resume, {@code status} repite
 * el HTTP, {@code detail} es el texto mostrable, {@code codigo} es el identificador estable que
 * usa la app para decidir la pantalla y {@code traza} cruza con el registro del servidor.</p>
 *
 * <p>{@code reintentarEnSegundos} y {@code requiereCaptcha} solo aparecen en los 429 y por eso se
 * omiten cuando son {@code null}.</p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Problema(
        String type,
        String title,
        int status,
        String detail,
        String codigo,
        String traza,
        Long reintentarEnSegundos,
        Boolean requiereCaptcha) {
}
