package mx.rutaluvianos.identidad.domain.instantanea;

import java.time.Instant;
import java.util.UUID;

import mx.rutaluvianos.identidad.domain.estado.EstadoRol;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Todo el estado de una {@link mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol} tal como está
 * guardado (decisión 142, docs/50 §15: nada de constructores de once parámetros posicionales donde
 * dos {@code UUID} se pueden intercambiar sin que el compilador se queje).
 *
 * <p>Quien lo construye es solo el adaptador de persistencia ({@code MapeadorUsuarioRol}); el dominio
 * vuelve a validar las mismas invariantes dentro de {@code reconstruir}.</p>
 *
 * @param negocioId   {@code null} cuando el rol no es de negocio (plataforma o global)
 * @param hasta       {@code null} = indefinido
 * @param asignadoPor {@code null} cuando lo asignó el sistema (alta, migración)
 * @param version     la lleva la persistencia; el agregado solo la transporta
 */
public record EstadoDelRol(
        AsignacionDeRolId id,
        UsuarioId usuarioId,
        UUID negocioId,
        Rol rol,
        EstadoRol estado,
        Instant desde,
        Instant hasta,
        UUID asignadoPor,
        Instant creadoEn,
        Instant actualizadoEn,
        long version) {
}
