package mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.UsuarioRolFila;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.instantanea.EstadoDelRol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Traduce entre {@link UsuarioRolFila} y el agregado {@link AsignacionDeRol}.
 *
 * <p><strong>Regla del mapeador:</strong> al leer usa {@link AsignacionDeRol#reconstruir(EstadoDelRol)}
 * y <strong>nunca</strong> {@code asignar(...)}; al escribir usa los accesores del dominio y no decide
 * nada. Reconstruir conserva el estado: una fila revocada se lee revocada, no se «resucita» activa.</p>
 *
 * <p><strong>El rol se traduce, no se copia.</strong> En la base el código está en la forma del
 * documento ({@code dueno}); en Java el enum está en mayúsculas ({@code DUENO}).
 * {@link Rol#deCodigo(String)} hace el puente y rechaza un valor inventado en vez de mapearlo a otro
 * rol, que es la única forma de que el catálogo siga siendo cerrado.</p>
 *
 * <p><strong>Decisión 153:</strong> todo {@link Instant} se trunca a microsegundos, al leer y al
 * escribir. Es la precisión real de {@code timestamptz}; sin truncar, la base redondearía por su cuenta
 * y la ida y vuelta dejaría de ser predecible.</p>
 *
 * <p>No es un bean de Spring: es una clase sin estado y el repositorio la usa tal cual.</p>
 */
public class MapeadorUsuarioRol {

    /** Fila guardada -> objeto de dominio, con todas sus invariantes. */
    public AsignacionDeRol aDominio(UsuarioRolFila fila) {
        return AsignacionDeRol.reconstruir(new EstadoDelRol(
                new AsignacionDeRolId(fila.getId()),
                new UsuarioId(fila.getUsuarioId()),
                fila.getNegocioId(),
                Rol.deCodigo(fila.getRol()),
                fila.getEstado(),
                micros(fila.getDesde()),
                micros(fila.getHasta()),
                fila.getAsignadoPor(),
                micros(fila.getCreadoEn()),
                micros(fila.getActualizadoEn()),
                fila.getVersion()));
    }

    /** Objeto de dominio -> fila, incluida la versión que traía. No toca el agregado. */
    public UsuarioRolFila aFila(AsignacionDeRol asignacion) {
        UsuarioRolFila fila = new UsuarioRolFila();
        fila.setId(asignacion.id().valor());
        fila.setUsuarioId(asignacion.usuarioId().valor());
        fila.setNegocioId(asignacion.negocioId().orElse(null));
        fila.setRol(asignacion.rol().codigo());
        fila.setEstado(asignacion.estado());
        fila.setDesde(micros(asignacion.desde()));
        fila.setHasta(micros(asignacion.hasta().orElse(null)));
        fila.setAsignadoPor(asignacion.asignadoPor().orElse(null));
        fila.setCreadoEn(micros(asignacion.creadoEn()));
        fila.setActualizadoEn(micros(asignacion.actualizadoEn()));
        fila.setVersion(asignacion.version());
        return fila;
    }

    /** Ver la decisión 153 en el javadoc de la clase. */
    private static Instant micros(Instant instante) {
        return instante == null ? null : instante.truncatedTo(ChronoUnit.MICROS);
    }
}
