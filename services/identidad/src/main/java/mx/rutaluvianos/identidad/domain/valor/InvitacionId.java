package mx.rutaluvianos.identidad.domain.valor;

import java.util.Objects;
import java.util.UUID;

/**
 * Identificador de una invitación. Lo genera la aplicación (UUID), nunca la base de datos, igual que
 * {@link AsignacionDeRolId}. <strong>No es el enlace</strong>: el valor secreto del enlace es otra cosa y
 * este identificador sí puede aparecer en respuestas y en la auditoría.
 */
public record InvitacionId(UUID valor) {

    public InvitacionId {
        Objects.requireNonNull(valor, "El identificador de la invitación es obligatorio");
    }

    public static InvitacionId generar() {
        return new InvitacionId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return valor.toString();
    }
}
