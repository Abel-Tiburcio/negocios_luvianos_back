package mx.rutaluvianos.identidad.domain.evento;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Se emitio al suspender la cuenta; notificaciones avisa y admin-bff lo muestra. */
public record UsuarioSuspendido(UsuarioId usuarioId, String motivo, Instant ocurridoEn) {

    public UsuarioSuspendido {
        Objects.requireNonNull(usuarioId, "El usuario del evento es obligatorio");
        Objects.requireNonNull(motivo, "El motivo del evento es obligatorio");
        Objects.requireNonNull(ocurridoEn, "La fecha del evento es obligatoria");
    }
}
