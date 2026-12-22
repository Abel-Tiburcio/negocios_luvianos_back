package mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio;

import java.sql.SQLException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo.MapeadorAuditoria;
import mx.rutaluvianos.identidad.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaNoRegistrada;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;

/**
 * Implementacion del puerto {@link RegistroDeAuditoria} sobre PostgreSQL (tabla
 * {@code identidad.auditoria}, migracion {@code V5}).
 *
 * <p><strong>{@code MANDATORY}:</strong> el registro exige una transaccion ya abierta (la de la
 * operacion sensible) y se une a ella; si no hay, falla en vez de abrir una propia. Asi no puede
 * existir una auditoria «suelta» que se confirme aunque la operacion se deshaga, ni al reves
 * (decision 254).</p>
 *
 * <p>Hace {@code persist} y {@code flush} en el acto: cualquier error de la base (un {@code CHECK},
 * un trigger, una conexion caida) sale <em>aqui</em> y no al confirmar. Se traduce a
 * {@link AuditoriaNoRegistrada} SIN encadenar la causa: solo clase del fallo y SQLState (H-2).</p>
 */
@Repository
public class RegistroDeAuditoriaJpa implements RegistroDeAuditoria {

    private final MapeadorAuditoria mapeador = new MapeadorAuditoria();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(EventoDeAuditoria evento) {
        try {
            em.persist(mapeador.aFila(evento));
            em.flush();
        } catch (RuntimeException fallo) {
            throw new AuditoriaNoRegistrada(evento.accion(), claseDelFondo(fallo), estadoSql(fallo));
        }
    }

    /** Clase de la causa mas profunda; solo el nombre, nunca el mensaje (trae la fila). */
    private static String claseDelFondo(Throwable fallo) {
        Throwable actual = fallo;
        while (actual.getCause() != null && actual.getCause() != actual) {
            actual = actual.getCause();
        }
        return actual.getClass().getName();
    }

    /** SQLState de la primera excepcion de base de datos de la cadena, si la hay. */
    private static String estadoSql(Throwable fallo) {
        for (Throwable actual = fallo; actual != null; actual = actual.getCause() == actual ? null : actual.getCause()) {
            if (actual instanceof SQLException sql) {
                return sql.getSQLState();
            }
        }
        return null;
    }
}
