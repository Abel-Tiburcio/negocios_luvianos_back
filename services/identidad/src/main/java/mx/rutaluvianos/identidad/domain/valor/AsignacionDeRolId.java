package mx.rutaluvianos.identidad.domain.valor;

import java.util.Objects;
import java.util.UUID;

/**
 * Identificador de una asignación de rol. Lo genera la aplicación (UUID), nunca la base de datos,
 * igual que {@link UsuarioId} y {@code SesionId}.
 */
public record AsignacionDeRolId(UUID valor) {

    public AsignacionDeRolId {
        Objects.requireNonNull(valor, "El identificador de la asignación es obligatorio");
    }

    public static AsignacionDeRolId generar() {
        return new AsignacionDeRolId(UUID.randomUUID());
    }

    public static AsignacionDeRolId de(String texto) {
        Objects.requireNonNull(texto, "El identificador de la asignación es obligatorio");
        return new AsignacionDeRolId(UUID.fromString(texto.trim()));
    }

    @Override
    public String toString() {
        return valor.toString();
    }
}
