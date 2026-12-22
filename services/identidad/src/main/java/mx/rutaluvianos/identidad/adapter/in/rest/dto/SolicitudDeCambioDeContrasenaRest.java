package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code PUT /v1/usuarios/yo/contrasena} (docs/85 §3, API 1.9.0): solo {@code actual} y {@code nueva}.
 *
 * <p>No hay campo para indicar de quién es la contraseña: la persona sale del token (W8). Un campo extra
 * ({@code usuarioId}, {@code correo}) se ignora. Las contraseñas no se imprimen nunca.</p>
 */
public record SolicitudDeCambioDeContrasenaRest(

        @NotBlank(message = "Escribe tu contraseña actual")
        @Size(max = 200, message = "La contraseña es demasiado larga")
        String actual,

        @NotBlank(message = "Escribe tu contraseña nueva")
        @Size(max = 200, message = "La contraseña es demasiado larga")
        String nueva) {

    @Override
    public String toString() {
        return "SolicitudDeCambioDeContrasenaRest[contraseñas ocultas]";
    }
}
