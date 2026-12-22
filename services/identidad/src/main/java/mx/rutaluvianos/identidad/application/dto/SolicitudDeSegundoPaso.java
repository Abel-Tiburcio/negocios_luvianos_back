package mx.rutaluvianos.identidad.application.dto;

import java.util.Objects;

import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * El código que escribió la persona para completar el segundo paso. Exactamente uno de los dos
 * campos de código viene con valor: {@code codigo} (los 6 dígitos de la app o del correo) o
 * {@code codigoDeRecuperacion}.
 *
 * <p>{@code recordarme} y {@code dispositivo} son los de la contraseña, que viajaron firmados en el
 * acceso intermedio. Los códigos nunca se imprimen.</p>
 */
public record SolicitudDeSegundoPaso(UsuarioId usuarioId,
                                     String codigo,
                                     String codigoDeRecuperacion,
                                     boolean recordarme,
                                     String dispositivo,
                                     String ip,
                                     String userAgent,
                                     String desafioId,
                                     java.time.Instant desafioExpira) {

    public SolicitudDeSegundoPaso {
        Objects.requireNonNull(usuarioId, "El usuario es obligatorio");
    }

    @Override
    public String toString() {
        return "SolicitudDeSegundoPaso[usuario=%s, dispositivo=%s, códigos ocultos]"
                .formatted(usuarioId, dispositivo);
    }
}
