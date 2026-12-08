package mx.rutaluvianos.identidad.application.dto;

import java.time.Instant;
import java.util.UUID;

import mx.rutaluvianos.identidad.domain.estado.EstadoRol;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Un rol tal como sale de los casos de uso ({@code ConsultarRoles}, {@code AsignarRol}) hacia el borde
 * (docs/69 §7).
 *
 * <p>Es una vista plana del agregado: identificador, de quién es, qué rol, en qué negocio y desde
 * cuándo. {@code negocioId} viaja {@code null} para los roles que no son de negocio —plataforma o
 * global—, que es la misma convención que la tabla y el agregado (docs/69 §4).</p>
 *
 * <p>No lleva datos de la persona (ni nombre ni correo): el {@code usuarioId} basta para que la app
 * cruce con lo que ya tenga. Así este DTO puede registrarse en un log sin filtrar datos personales
 * (docs/50 §14).</p>
 */
public record RolAsignado(AsignacionDeRolId id,
                          UsuarioId usuarioId,
                          Rol rol,
                          UUID negocioId,
                          EstadoRol estado,
                          Instant desde,
                          Instant hasta,
                          UUID asignadoPor) {

    /** Vista plana de la asignación; no decide nada, solo copia. */
    public static RolAsignado de(AsignacionDeRol asignacion) {
        return new RolAsignado(
                asignacion.id(),
                asignacion.usuarioId(),
                asignacion.rol(),
                asignacion.negocioId().orElse(null),
                asignacion.estado(),
                asignacion.desde(),
                asignacion.hasta().orElse(null),
                asignacion.asignadoPor().orElse(null));
    }
}
