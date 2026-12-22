package mx.rutaluvianos.identidad.domain.valor;

import java.util.Objects;
import java.util.UUID;

/** Identificador de un código de recuperación del segundo paso. */
public record CodigoDeRecuperacionId(UUID valor) {

    public CodigoDeRecuperacionId {
        Objects.requireNonNull(valor, "El identificador del código de recuperación es obligatorio");
    }

    public static CodigoDeRecuperacionId generar() {
        return new CodigoDeRecuperacionId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return valor.toString();
    }
}
