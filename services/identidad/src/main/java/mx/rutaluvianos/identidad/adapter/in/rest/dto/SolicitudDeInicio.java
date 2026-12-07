package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;

/**
 * Cuerpo de {@code POST /v1/sesiones} (docs/59 seccion 3.5).
 *
 * <p>Valida el <strong>formato</strong> en el borde: correo con forma de correo, contrasena no
 * vacia y dispositivo de 120 caracteres como maximo (el mismo limite del agregado). Que la
 * contrasena sea la correcta y que la cuenta exista lo decide el dominio.</p>
 *
 * <p><strong>La contrasena nunca se imprime:</strong> {@link #toString()} la sustituye por
 * {@code oculta} y enmascara el correo (docs/50 seccion 14, H-01).</p>
 */
public record SolicitudDeInicio(
        @NotBlank(message = "Escribe tu correo")
        @Email(message = "El correo no tiene un formato válido")
        @Size(max = 254, message = "El correo es demasiado largo")
        String correo,

        @NotBlank(message = "Escribe tu contraseña")
        @Size(max = 200, message = "La contraseña es demasiado larga")
        String contrasena,

        boolean recordarme,

        @Size(max = 120, message = "El nombre del dispositivo es demasiado largo")
        String dispositivo) {

    /** Contrasena oculta y correo enmascarado (docs/50 §14). */
    @Override
    public String toString() {
        return "SolicitudDeInicio[correo=%s, recordarme=%s, dispositivo=%s, contrasena oculta]"
                .formatted(Enmascarador.correo(correo), recordarme, dispositivo);
    }
}
