package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de {@code POST /v1/usuarios/yo/invitaciones/aceptar} (API 1.8.0): solo el enlace. */
public record SolicitudDeAceptacionRest(
        @NotBlank(message = "Falta el enlace de la invitación")
        @Size(max = 200, message = "El enlace de la invitación no es válido")
        String token) {

    @Override
    public String toString() {
        return "SolicitudDeAceptacionRest[token oculto]";
    }
}
