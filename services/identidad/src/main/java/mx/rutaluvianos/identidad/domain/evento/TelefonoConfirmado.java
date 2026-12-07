package mx.rutaluvianos.identidad.domain.evento;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Se emitio al confirmar el telefono con el codigo SMS. */
public record TelefonoConfirmado(UsuarioId usuarioId, Telefono telefono, Instant ocurridoEn) {

    public TelefonoConfirmado {
        Objects.requireNonNull(usuarioId, "El usuario del evento es obligatorio");
        Objects.requireNonNull(telefono, "El telefono del evento es obligatorio");
        Objects.requireNonNull(ocurridoEn, "La fecha del evento es obligatoria");
    }
}
