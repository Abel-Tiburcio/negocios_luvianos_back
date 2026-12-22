package mx.rutaluvianos.catalogo.domain.valor;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.RolDeNegocio;

/**
 * Quien hace la llamada: su identificador y los roles de negocio que el token de `identidad` le da.
 * Es inmutable; la lista se copia al construirlo. No hay forma de agregarse roles después.
 */
public record Actor(UUID usuarioId, List<AsignacionDeRol> roles) {

    public Actor {
        Objects.requireNonNull(usuarioId, "El usuario es obligatorio");
        roles = List.copyOf(Objects.requireNonNull(roles, "Los roles son obligatorios"));
    }

    /** El rol del actor en ese negocio exacto que esté entre {@code aceptados}, si lo tiene. */
    public Optional<AsignacionDeRol> rolEn(UUID negocioId, RolDeNegocio... aceptados) {
        for (AsignacionDeRol asignacion : roles) {
            if (!asignacion.negocioId().equals(negocioId)) {
                continue;
            }
            for (RolDeNegocio aceptado : aceptados) {
                if (asignacion.rol() == aceptado) {
                    return Optional.of(asignacion);
                }
            }
        }
        return Optional.empty();
    }
}
