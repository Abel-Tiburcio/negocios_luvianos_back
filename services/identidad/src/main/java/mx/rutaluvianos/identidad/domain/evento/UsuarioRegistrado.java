package mx.rutaluvianos.identidad.domain.evento;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Se emitio al crear la cuenta: dispara el envio de la liga de correo y el codigo SMS. */
public record UsuarioRegistrado(UsuarioId usuarioId, Correo correo, Telefono telefono, Instant ocurridoEn) {

    public UsuarioRegistrado {
        Objects.requireNonNull(usuarioId, "El usuario del evento es obligatorio");
        Objects.requireNonNull(correo, "El correo del evento es obligatorio");
        Objects.requireNonNull(telefono, "El telefono del evento es obligatorio");
        Objects.requireNonNull(ocurridoEn, "La fecha del evento es obligatoria");
    }
}
