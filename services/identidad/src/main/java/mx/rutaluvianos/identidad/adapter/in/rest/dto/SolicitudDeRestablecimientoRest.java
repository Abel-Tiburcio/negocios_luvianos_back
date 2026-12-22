package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import mx.rutaluvianos.identidad.application.soporte.Enmascarador;

/**
 * Cuerpo de {@code POST /v1/contrasena/restablecimiento} (docs/85 §2, API 1.9.0).
 *
 * <p>Valida solo el <strong>formato</strong> en el borde, y de forma que no dependa de la cuenta: que vengan
 * los tres datos y que no sean absurdamente largos (un texto de megabytes llegaría a Argon2id). El código
 * no se limita a seis dígitos a propósito: uno mal escrito debe recibir el mismo 400 {@code CODIGO_INVALIDO}
 * que uno equivocado. La contraseña débil la rechaza el dominio ({@code CONTRASENA_DEBIL}).</p>
 *
 * <p>Ni la contraseña ni el código se imprimen: {@link #toString()} los oculta (docs/85 C11).</p>
 */
public record SolicitudDeRestablecimientoRest(

        @NotBlank(message = "Escribe tu correo")
        @Size(max = 254, message = "El correo es demasiado largo")
        String correo,

        @NotBlank(message = "Escribe el código que te enviamos")
        @Size(max = 64, message = "El código es demasiado largo")
        String codigo,

        @NotBlank(message = "Escribe tu contraseña nueva")
        @Size(max = 200, message = "La contraseña es demasiado larga")
        String nuevaContrasena) {

    @Override
    public String toString() {
        return "SolicitudDeRestablecimientoRest[correo=%s, codigo y contraseña ocultos]"
                .formatted(Enmascarador.correo(correo));
    }
}
