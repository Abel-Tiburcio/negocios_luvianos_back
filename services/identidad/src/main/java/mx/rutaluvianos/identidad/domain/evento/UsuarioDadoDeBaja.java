package mx.rutaluvianos.identidad.domain.evento;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Se emitio al dar de baja la cuenta: identidad anonimiza y auditoria conserva el rastro. */
public record UsuarioDadoDeBaja(UsuarioId usuarioId, String motivo, Instant ocurridoEn) {

    public UsuarioDadoDeBaja {
        Objects.requireNonNull(usuarioId, "El usuario del evento es obligatorio");
        Objects.requireNonNull(motivo, "El motivo del evento es obligatorio");
        Objects.requireNonNull(ocurridoEn, "La fecha del evento es obligatoria");
    }
}
