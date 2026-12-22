package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /v1/sesiones/cambio-contrasena} (docs/85 §4, API 1.9.0): solo la contraseña nueva.
 * La persona sale del acceso intermedio. La contraseña no se imprime nunca.
 */
public record SolicitudDeCambioForzosoRest(

        @NotBlank(message = "Escribe tu contraseña nueva")
        @Size(max = 200, message = "La contraseña es demasiado larga")
        String nueva) {

    @Override
    public String toString() {
        return "SolicitudDeCambioForzosoRest[contraseña oculta]";
    }
}
