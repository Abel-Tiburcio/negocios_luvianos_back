package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import mx.rutaluvianos.identidad.application.dto.CanalEnvio;

/**
 * Respuesta de {@code POST /v1/codigos} con 202 (docs/59 §3.2).
 *
 * <p><strong>Idéntica exista o no la cuenta</strong> (decisión 136): ni contadores, ni fechas, ni
 * "ya te enviamos uno". Solo si se aceptó la solicitud y por qué canal saldría el código, que lo
 * decide el tipo pedido, no la cuenta.</p>
 */
public record CodigoAceptado(boolean enviado, CanalEnvio canal) {
}
