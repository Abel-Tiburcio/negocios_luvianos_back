package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.hibernate.LockOptions;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ReservaStockFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo.MapeadorReserva;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioReservas;
import mx.rutaluvianos.catalogo.domain.error.ReservaEnConflicto;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeReserva;
import mx.rutaluvianos.catalogo.domain.modelo.Reserva;

/**
 * Reservas sobre PostgreSQL con JPA. Exige la transacción de servicio ({@code MANDATORY}: la RLS solo deja ver y escribir la tabla
 * con la marca de servicio). Los candados se toman con {@code ORDER BY} por identificador: PostgreSQL toma los candados en el orden
 * en que salen las filas, así que todos los que piden las mismas filas las toman en el mismo orden. El estado se cambia con un
 * {@code UPDATE} de solo ese campo (lo único que la base deja cambiar).
 */
@Repository
public class RepositorioReservasJpa implements RepositorioReservas {

    static final String INDICE_DE_PEDIDO = "uq_reserva_pedido_articulo";

    private static final String DEL_PEDIDO = """
            SELECT r FROM ReservaStockFila r WHERE r.pedidoId = :pedidoId ORDER BY r.id
            """;

    private static final String DEL_GRUPO = """
            SELECT r FROM ReservaStockFila r WHERE r.reservaId = :reservaId ORDER BY r.id
            """;

    private static final String CAMBIAR_ESTADO = """
            UPDATE ReservaStockFila r SET r.estado = :estado, r.actualizadoEn = :ahora
            WHERE r.reservaId = :reservaId AND r.estado = 'ACTIVA'
            """;

    private static final String VENCIDAS = """
            SELECT r.reservaId FROM ReservaStockFila r WHERE r.estado = 'ACTIVA' AND r.expiraEn <= :ahora
            GROUP BY r.reservaId ORDER BY MIN(r.expiraEn), r.reservaId
            """;

    private static final String DE_LOS_GRUPOS = """
            SELECT r FROM ReservaStockFila r WHERE r.reservaId IN :reservaIds ORDER BY r.reservaId, r.id
            """;

    private static final String RENGLONES_POR_GRUPO = """
            SELECT r.reservaId, COUNT(r) FROM ReservaStockFila r WHERE r.reservaId IN :reservaIds GROUP BY r.reservaId
            """;

    private final MapeadorReserva mapeador = new MapeadorReserva();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Reserva> buscarDelPedido(UUID pedidoId) {
        return mapeador.aDominio(em.createQuery(DEL_PEDIDO, ReservaStockFila.class).setParameter("pedidoId", pedidoId)
                .getResultList());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Reserva> buscarBloqueando(UUID reservaId) {
        List<ReservaStockFila> filas = em.createQuery(DEL_GRUPO, ReservaStockFila.class)
                .setParameter("reservaId", reservaId)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
        return mapeador.aDominio(filas).stream().findFirst();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void guardarNueva(Reserva reserva) {
        try {
            mapeador.aFilasNuevas(reserva, UUID::randomUUID).forEach(em::persist);
            em.flush();
        } catch (PersistenceException fallo) {
            throw traducir(fallo);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void cambiarEstado(Reserva reserva) {
        int cambiados = em.createQuery(CAMBIAR_ESTADO)
                .setParameter("estado", reserva.estado().name())
                .setParameter("ahora", reserva.actualizadaEn())
                .setParameter("reservaId", reserva.id())
                .executeUpdate();
        if (cambiados != reserva.renglones().size()) {
            // Los renglones se tomaron antes con candado: que no coincidan es una base inconsistente, no un error de quien llamó.
            throw new IllegalStateException("La reserva no tiene todos sus renglones activos");
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<UUID> vencidas(Instant ahora, int maximo) {
        return em.createQuery(VENCIDAS, UUID.class).setParameter("ahora", ahora).setMaxResults(maximo).getResultList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Reserva> bloquearVencidas(Collection<UUID> reservaIds, Instant ahora) {
        if (reservaIds.isEmpty()) {
            return List.of();
        }
        List<ReservaStockFila> tomadas = em.createQuery(DE_LOS_GRUPOS, ReservaStockFila.class)
                .setParameter("reservaIds", reservaIds)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .setHint("jakarta.persistence.lock.timeout", LockOptions.SKIP_LOCKED)
                .getResultList();
        Map<UUID, Long> total = new HashMap<>();
        for (Object[] fila : em.createQuery(RENGLONES_POR_GRUPO, Object[].class)
                .setParameter("reservaIds", reservaIds).getResultList()) {
            total.put((UUID) fila[0], (Long) fila[1]);
        }
        List<Reserva> completas = new ArrayList<>();
        for (Reserva reserva : mapeador.aDominio(tomadas)) {
            boolean completa = total.getOrDefault(reserva.id(), -1L) == reserva.renglones().size();
            if (completa && reserva.estado() == EstadoDeReserva.ACTIVA && reserva.estaVencida(ahora)) {
                completas.add(reserva);
            }
        }
        return completas;
    }

    private static RuntimeException traducir(PersistenceException fallo) {
        for (Throwable actual = fallo; actual != null; actual = actual.getCause() == actual ? null : actual.getCause()) {
            if (actual instanceof org.hibernate.exception.ConstraintViolationException violacion
                    && INDICE_DE_PEDIDO.equals(violacion.getConstraintName())) {
                return new ReservaEnConflicto();
            }
        }
        return fallo;
    }
}
