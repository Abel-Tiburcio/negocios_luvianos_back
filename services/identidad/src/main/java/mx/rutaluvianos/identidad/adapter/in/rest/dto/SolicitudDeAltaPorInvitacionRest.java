package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;

/**
 * Cuerpo de {@code POST /v1/invitaciones/aceptar} (API 1.8.0): aceptar <strong>sin cuenta</strong>. El
 * correo no se escribe: es el de la invitación. El enlace va en el <em>cuerpo</em> y no en la ruta, para
 * que no quede en el registro de accesos ni en el historial.
 *
 * <p>Valida formato; el largo real de la contraseña y las reglas del nombre y del teléfono son del
 * dominio (las del registro). {@link #toString()} no imprime ni el enlace ni la contraseña.</p>
 */
public record SolicitudDeAltaPorInvitacionRest(
        @NotBlank(message = "Falta el enlace de la invitación")
        @Size(max = 200, message = "El enlace de la invitación no es válido")
        String token,

        @NotBlank(message = "Escribe tu nombre")
        @Size(min = 2, max = 80, message = "El nombre debe tener entre 2 y 80 caracteres")
        String nombre,

        @NotBlank(message = "Escribe tus apellidos")
        @Size(min = 2, max = 80, message = "Los apellidos deben tener entre 2 y 80 caracteres")
        String apellidos,

        @NotBlank(message = "Escribe tu teléfono")
        @Pattern(regexp = "^\\+?[0-9\\s().-]{10,20}$",
                message = "El teléfono debe tener entre 10 y 20 dígitos")
        String telefono,

        @NotBlank(message = "Escribe una contraseña")
        @Size(max = 200, message = "La contraseña es demasiado larga")
        String contrasena) {

    @Override
    public String toString() {
        return "SolicitudDeAltaPorInvitacionRest[token oculto, nombre=oculto, telefono=%s, contrasena oculta]"
                .formatted(Enmascarador.telefono(telefono));
    }
}
