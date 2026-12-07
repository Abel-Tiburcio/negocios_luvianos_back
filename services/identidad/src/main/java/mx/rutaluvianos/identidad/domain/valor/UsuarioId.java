package mx.rutaluvianos.identidad.domain.valor;

import java.util.Objects;
import java.util.UUID;

/**
 * Identificador del usuario. Lo genera la aplicacion (UUID), nunca la base de datos.
 */
public record UsuarioId(UUID valor) {

    public UsuarioId {
        Objects.requireNonNull(valor, "El identificador del usuario es obligatorio");
    }

    public static UsuarioId generar() {
        return new UsuarioId(UUID.randomUUID());
    }

    public static UsuarioId de(String texto) {
        Objects.requireNonNull(texto, "El identificador del usuario es obligatorio");
        return new UsuarioId(UUID.fromString(texto.trim()));
    }

    @Override
    public String toString() {
        return valor.toString();
    }
}
