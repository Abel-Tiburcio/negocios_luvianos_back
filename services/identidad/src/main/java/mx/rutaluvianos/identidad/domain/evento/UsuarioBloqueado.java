package mx.rutaluvianos.identidad.domain.evento;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Se emitio al bloquear la cuenta: conserva motivo y fecha para auditoria y admin-bff lo
 * muestra (docs/50 seccion 6).
 */
public record UsuarioBloqueado(UsuarioId usuarioId, String motivo, Instant ocurridoEn) {

    public UsuarioBloqueado {
        Objects.requireNonNull(usuarioId, "El usuario del evento es obligatorio");
        Objects.requireNonNull(motivo, "El motivo del evento es obligatorio");
        Objects.requireNonNull(ocurridoEn, "La fecha del evento es obligatoria");
    }
}
