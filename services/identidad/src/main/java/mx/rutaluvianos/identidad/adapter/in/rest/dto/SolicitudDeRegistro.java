package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;

/**
 * Cuerpo de {@code POST /v1/usuarios} (docs/59 §3.1).
 *
 * <p>Valida el <strong>formato</strong> en el borde: que venga lo obligatorio, que el correo
 * tenga forma de correo y que los textos no sean enormes. Las reglas de negocio —longitud real
 * de la contraseña, teléfono mexicano, nombres sin números, correo repetido— las siguen
 * decidiendo los objetos de valor del dominio; este DTO nunca las sustituye (docs/59 §1).</p>
 *
 * <p><strong>La contraseña nunca se imprime.</strong> {@link #toString()} la sustituye por
 * {@code oculta} y enmascara correo y teléfono, igual que los DTO de aplicación
 * (docs/50 §14). El registro de la petición tampoco guarda el cuerpo.</p>
 */
public record SolicitudDeRegistro(
        @NotBlank(message = "Escribe tu nombre")
        @Size(min = 2, max = 80, message = "El nombre debe tener entre 2 y 80 caracteres")
        String nombre,

        @NotBlank(message = "Escribe tus apellidos")
        @Size(min = 2, max = 80, message = "Los apellidos deben tener entre 2 y 80 caracteres")
        String apellidos,

        @NotBlank(message = "Escribe tu correo")
        @Email(message = "El correo no tiene un formato válido")
        @Size(max = 254, message = "El correo es demasiado largo")
        String correo,

        @NotBlank(message = "Escribe tu teléfono")
        @Pattern(regexp = "^\\+?[0-9\\s().-]{10,20}$",
                message = "El teléfono debe tener entre 10 y 20 dígitos")
        String telefono,

        @NotBlank(message = "Escribe una contraseña")
        @Size(max = 200, message = "La contraseña es demasiado larga")
        String contrasena,

        @Past(message = "La fecha de nacimiento no puede estar en el futuro")
        LocalDate fechaNacimiento,

        boolean aceptaMarketing) {

    /** Sin contraseña y con los datos personales enmascarados (docs/50 §14). */
    @Override
    public String toString() {
        return """
                SolicitudDeRegistro[nombre=oculto, apellidos=oculto, correo=%s, telefono=%s, \
                contrasena oculta, aceptaMarketing=%s]""".formatted(Enmascarador.correo(correo),
                        Enmascarador.telefono(telefono), aceptaMarketing);
    }
}
