package mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.InvitacionFila;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.instantanea.EstadoDeLaInvitacion;
import mx.rutaluvianos.identidad.domain.modelo.Invitacion;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.InvitacionId;

/**
 * Traduce entre {@link InvitacionFila} y el agregado {@link Invitacion}. Al leer usa
 * {@link Invitacion#reconstruir}, nunca {@code invitar}; el rol se traduce por su código del catálogo
 * y todo {@link Instant} se trunca a microsegundos (decisión 153).
 */
public class MapeadorInvitacion {

    public Invitacion aDominio(InvitacionFila fila) {
        return Invitacion.reconstruir(new EstadoDeLaInvitacion(
                new InvitacionId(fila.getId()),
                new Correo(fila.getCorreo()),
                Rol.deCodigo(fila.getRol()),
                fila.getNegocioId(),
                fila.getInvitadoPor(),
                fila.getTokenHash(),
                micros(fila.getCreadoEn()),
                micros(fila.getVenceEn()),
                fila.getEstado(),
                micros(fila.getAceptadaEn()),
                fila.getUsuarioId(),
                micros(fila.getActualizadoEn())));
    }

    public InvitacionFila aFila(Invitacion invitacion) {
        InvitacionFila fila = new InvitacionFila();
        fila.setId(invitacion.id().valor());
        fila.setCorreo(invitacion.correo().valor());
        fila.setRol(invitacion.rol().codigo());
        fila.setNegocioId(invitacion.negocioId().orElse(null));
        fila.setInvitadoPor(invitacion.invitadoPor());
        fila.setTokenHash(invitacion.huellaDelEnlace());
        fila.setCreadoEn(micros(invitacion.creadoEn()));
        fila.setVenceEn(micros(invitacion.venceEn()));
        fila.setEstado(invitacion.estado());
        fila.setAceptadaEn(micros(invitacion.aceptadaEn().orElse(null)));
        fila.setUsuarioId(invitacion.usuarioId().orElse(null));
        fila.setActualizadoEn(micros(invitacion.actualizadoEn()));
        return fila;
    }

    private static Instant micros(Instant instante) {
        return instante == null ? null : instante.truncatedTo(ChronoUnit.MICROS);
    }
}
