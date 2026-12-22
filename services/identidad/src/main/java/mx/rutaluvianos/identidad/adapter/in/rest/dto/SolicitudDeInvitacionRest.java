package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;

/**
 * Cuerpo de {@code POST /v1/negocios/{negocioId}/invitaciones} y de
 * {@code POST /v1/plataforma/personal/invitaciones} (API 1.8.0): a quién y con qué rol. El negocio va en la
 * ruta, no aquí: así el cuerpo no puede decir «soy dueño de otro».
 *
 * <p>Solo valida formato; qué rol se puede dar y quién puede darlo lo deciden el dominio y el caso de
 * uso. Si esto llega a un registro, el correo se enmascara.</p>
 */
public record SolicitudDeInvitacionRest(
        @NotBlank(message = "Escribe el correo de la persona")
        @Email(message = "El correo no tiene un formato válido")
        @Size(max = 254, message = "El correo es demasiado largo")
        String correo,

        @NotBlank(message = "Escribe el rol")
        @Size(max = 30, message = "El rol no es válido")
        String rol) {

    @Override
    public String toString() {
        return "SolicitudDeInvitacionRest[correo=%s, rol=%s]".formatted(Enmascarador.correo(correo), rol);
    }
}
