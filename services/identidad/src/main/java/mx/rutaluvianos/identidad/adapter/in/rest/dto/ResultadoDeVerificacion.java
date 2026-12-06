package mx.rutaluvianos.identidad.adapter.in.rest.dto;

/**
 * Respuesta de {@code POST /v1/usuarios/correo/verificacion} y
 * {@code POST /v1/usuarios/telefono/verificacion} con 200 (docs/59 §3.3 y §3.4).
 *
 * <p>Lleva <strong>solo</strong> el estado resultante: {@code ACTIVO} si ya están las dos
 * verificaciones y {@code PENDIENTE} si todavía falta la otra. Ni el código, ni el correo, ni el
 * teléfono, ni el id de la cuenta salen en esta respuesta.</p>
 */
public record ResultadoDeVerificacion(String estado) {
}
