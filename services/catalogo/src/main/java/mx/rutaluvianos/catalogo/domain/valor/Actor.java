package mx.rutaluvianos.catalogo.domain.valor;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.RolDeNegocio;

/**
 * Quien hace la llamada: su identificador, los roles de negocio que el token de `identidad` le da y si es
 * administradora de la plataforma ({@code admin}) con la sesión que pasó el segundo paso ({@code amr=mfa}).
 * Es inmutable; la lista se copia al construirlo. No hay forma de agregarse roles después.
 *
 * <p>{@code cuentaActiva} es {@code est=ACTIVO} en el token: la cuenta ya verificó su correo y su teléfono (en `identidad`
 * solo se pasa de PENDIENTE a ACTIVO con los dos verificados). Los constructores cortos dejan en falso lo que no se dice:
 * es la persona más restringida (ni admin, ni segundo paso, ni cuenta activa).</p>
 */
public record Actor(UUID usuarioId, List<AsignacionDeRol> roles, boolean esAdmin, boolean conSegundoPaso,
        boolean cuentaActiva) {

    public Actor {
        Objects.requireNonNull(usuarioId, "El usuario es obligatorio");
        roles = List.copyOf(Objects.requireNonNull(roles, "Los roles son obligatorios"));
    }

    /** Sin las marcas de admin ni de cuenta activa (la forma más restringida). */
    public Actor(UUID usuarioId, List<AsignacionDeRol> roles) {
        this(usuarioId, roles, false, false, false);
    }

    /** Sin la marca de cuenta activa: no puede crear ni editar negocios. */
    public Actor(UUID usuarioId, List<AsignacionDeRol> roles, boolean esAdmin, boolean conSegundoPaso) {
        this(usuarioId, roles, esAdmin, conSegundoPaso, false);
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
