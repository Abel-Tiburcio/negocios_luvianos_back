package mx.rutaluvianos.identidad.domain.evento;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Se emitio al verificar el correo (o al confirmar un cambio de correo). */
public record CorreoVerificado(UsuarioId usuarioId, Correo correo, Instant ocurridoEn) {

    public CorreoVerificado {
        Objects.requireNonNull(usuarioId, "El usuario del evento es obligatorio");
        Objects.requireNonNull(correo, "El correo del evento es obligatorio");
        Objects.requireNonNull(ocurridoEn, "La fecha del evento es obligatoria");
    }
}
