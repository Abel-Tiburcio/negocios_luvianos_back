package mx.rutaluvianos.identidad.adapter.in.rest.dto;

/**
 * Respuesta de {@code POST /v1/usuarios} con 201 (docs/59 §3.1).
 *
 * <p>Lleva lo mínimo para que la app pinte la pantalla: el id, el estado, el correo
 * <strong>enmascarado</strong> y el siguiente paso. Nunca la contraseña, nunca el hash y nunca el
 * correo completo en una respuesta que pueda acabar en un registro o en una captura.</p>
 */
public record RegistroAceptado(String id, String estado, String correo, String mensaje) {

    /** Texto fijo de docs/59 §3.1; no depende de datos de la cuenta. */
    public static final String MENSAJE =
            "Te enviamos un código a tu correo para activar la cuenta";
}
