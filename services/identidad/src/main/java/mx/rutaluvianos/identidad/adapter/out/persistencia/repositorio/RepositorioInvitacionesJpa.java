package mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio;

import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.Query;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.InvitacionFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo.MapeadorInvitacion;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioInvitaciones;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;
import mx.rutaluvianos.identidad.domain.estado.EstadoInvitacion;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.Invitacion;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.InvitacionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * {@link RepositorioInvitaciones} sobre {@code identidad.invitacion} (V8).
 *
 * <p><strong>Escrituras condicionadas.</strong> {@link #gastar} y {@link #anular} son un solo
 * {@code UPDATE ... WHERE estado = 'PENDIENTE'}: la base decide quién gana. Dos aceptaciones del mismo
 * enlace a la vez: la segunda espera el candado de la fila, vuelve a evaluar el {@code WHERE} cuando la
 * primera confirma, ya no ve {@code PENDIENTE} y cambia cero filas (I11).</p>
 *
 * <p><strong>Lo leído se desvincula</strong> del contexto de persistencia: las escrituras masivas no
 * actualizan las entidades ya cargadas, y una segunda lectura en la misma transacción devolvería el
 * estado viejo.</p>
 */
@Repository
public class RepositorioInvitacionesJpa implements RepositorioInvitaciones {

    private static final String POR_HUELLA = """
            SELECT i FROM InvitacionFila i WHERE i.tokenHash = :huella
            """;

    /** Primero las ya vencidas (VENCIDA), después el resto de las pendientes (ANULADA). */
    private static final String CERRAR_VENCIDAS = """
            UPDATE InvitacionFila i SET i.estado = :nuevo, i.actualizadoEn = :ahora
            WHERE i.correo = :correo AND i.rol = :rol AND %s
              AND i.estado = :pendiente AND i.venceEn <= :ahora
            """;
    private static final String CERRAR_VIGENTES = """
            UPDATE InvitacionFila i SET i.estado = :nuevo, i.actualizadoEn = :ahora
            WHERE i.correo = :correo AND i.rol = :rol AND %s
              AND i.estado = :pendiente AND i.venceEn > :ahora
            """;
    private static final String DE_ESE_NEGOCIO = "i.negocioId = :negocioId";
    private static final String DE_PLATAFORMA = "i.negocioId IS NULL";

    private static final String GASTAR = """
            UPDATE InvitacionFila i
            SET i.estado = :aceptada, i.aceptadaEn = :ahora, i.usuarioId = :usuario, i.actualizadoEn = :ahora
            WHERE i.id = :id AND i.estado = :pendiente AND i.venceEn > :ahora
            """;

    private static final String ANULAR = """
            UPDATE InvitacionFila i SET i.estado = :anulada, i.actualizadoEn = :ahora
            WHERE i.id = :id AND i.estado = :pendiente
            """;

    /** Una sola invitación PENDIENTE por correo, rol y negocio (I8). */
    private static final String RESTRICCION_PENDIENTE = "uq_invitacion_pendiente";

    private final MapeadorInvitacion mapeador = new MapeadorInvitacion();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional
    public void guardar(Invitacion invitacion) {
        InvitacionFila fila = mapeador.aFila(invitacion);
        try {
            em.persist(fila);
            em.flush();
            em.detach(fila);
        } catch (PersistenceException | DataIntegrityViolationException error) {
            if (esDeLaPendienteUnica(error)) {
                // Dos invitaciones al mismo correo, rol y negocio a la vez: la segunda es un choque, no un 500.
                throw new ConcurrenciaEnConflicto();
            }
            throw error;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Invitacion> buscarPorId(InvitacionId id) {
        InvitacionFila fila = em.find(InvitacionFila.class, id.valor());
        if (fila == null) {
            return Optional.empty();
        }
        em.detach(fila);
        return Optional.of(mapeador.aDominio(fila));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Invitacion> buscarPorHuella(String huella) {
        if (huella == null || huella.isBlank()) {
            return Optional.empty();
        }
        return em.createQuery(POR_HUELLA, InvitacionFila.class)
                .setParameter("huella", huella)
                .getResultStream()
                .findFirst()
                .map(fila -> {
                    em.detach(fila);
                    return mapeador.aDominio(fila);
                });
    }

    @Override
    @Transactional
    public int cerrarPendientes(Correo correo, Rol rol, UUID negocioId, Instant ahora) {
        String clausula = negocioId == null ? DE_PLATAFORMA : DE_ESE_NEGOCIO;
        em.flush();
        cerrar(CERRAR_VENCIDAS.formatted(clausula), EstadoInvitacion.VENCIDA, correo, rol,
                negocioId, ahora);
        int anuladas = cerrar(CERRAR_VIGENTES.formatted(clausula), EstadoInvitacion.ANULADA, correo, rol,
                negocioId, ahora);
        em.flush();
        return anuladas;
    }

    private int cerrar(String consulta, EstadoInvitacion nuevo, Correo correo, Rol rol, UUID negocioId,
            Instant ahora) {
        Query actualizar = em.createQuery(consulta)
                .setParameter("nuevo", nuevo)
                .setParameter("ahora", micros(ahora))
                .setParameter("correo", correo.valor())
                .setParameter("rol", rol.codigo())
                .setParameter("pendiente", EstadoInvitacion.PENDIENTE);
        if (negocioId != null) {
            actualizar.setParameter("negocioId", negocioId);
        }
        return actualizar.executeUpdate();
    }

    @Override
    @Transactional
    public boolean gastar(InvitacionId id, UsuarioId quien, Instant ahora) {
        em.flush();
        int filas = em.createQuery(GASTAR)
                .setParameter("aceptada", EstadoInvitacion.ACEPTADA)
                .setParameter("pendiente", EstadoInvitacion.PENDIENTE)
                .setParameter("ahora", micros(ahora))
                .setParameter("usuario", quien.valor())
                .setParameter("id", id.valor())
                .executeUpdate();
        return filas == 1;
    }

    @Override
    @Transactional
    public boolean anular(InvitacionId id, Instant ahora) {
        em.flush();
        int filas = em.createQuery(ANULAR)
                .setParameter("anulada", EstadoInvitacion.ANULADA)
                .setParameter("pendiente", EstadoInvitacion.PENDIENTE)
                .setParameter("ahora", micros(ahora))
                .setParameter("id", id.valor())
                .executeUpdate();
        return filas == 1;
    }

    private static Instant micros(Instant instante) {
        return instante.truncatedTo(ChronoUnit.MICROS);
    }

    /** SQLSTATE 23505 sobre {@code uq_invitacion_pendiente}. */
    private static boolean esDeLaPendienteUnica(Throwable error) {
        boolean unicidad = false;
        String restriccion = null;
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                unicidad = true;
            }
            if (causa instanceof ConstraintViolationException violacion && violacion.getConstraintName() != null) {
                restriccion = violacion.getConstraintName();
            }
        }
        return unicidad && restriccion != null && restriccion.contains(RESTRICCION_PENDIENTE);
    }
}
