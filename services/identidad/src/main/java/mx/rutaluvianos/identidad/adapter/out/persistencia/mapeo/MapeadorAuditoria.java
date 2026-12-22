package mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo;

import java.time.temporal.ChronoUnit;
import java.util.UUID;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.AuditoriaFila;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;

/**
 * Arma la fila {@link AuditoriaFila} a partir de un {@link EventoDeAuditoria}.
 *
 * <p>Una sola direccion: la auditoria no se lee de vuelta hacia el dominio (no hay agregado, solo
 * hechos que se anotan). El evento ya viene sin secretos; aqui no se vuelve a decidir nada.</p>
 */
public class MapeadorAuditoria {

    public AuditoriaFila aFila(EventoDeAuditoria evento) {
        AuditoriaFila fila = new AuditoriaFila();
        fila.setId(UUID.randomUUID());
        fila.setUsuarioId(evento.usuarioId());
        fila.setAccion(evento.accion());
        fila.setEntidad(evento.entidad());
        fila.setEntidadId(evento.entidadId());
        fila.setNegocioId(evento.negocioId());
        if (evento.permisoUsado() != null) {
            fila.setPermisoTipo(evento.permisoUsado().tipo());
            fila.setPermisoRef(evento.permisoUsado().ref());
        }
        fila.setResultado(evento.resultado().codigo());
        fila.setOrigen(evento.origen().codigo());
        fila.setIp(evento.ip());
        fila.setUserAgent(evento.userAgent());
        fila.setDatosAntes(evento.datosAntes());
        fila.setDatosDespues(evento.datosDespues());
        // Decision 153: la misma precision que las otras tablas timestamptz.
        fila.setCreadoEn(evento.creadoEn().truncatedTo(ChronoUnit.MICROS));
        return fila;
    }
}
