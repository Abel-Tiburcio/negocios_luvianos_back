package mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.CodigoDeRecuperacionFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo.MapeadorSegundoPaso;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigosDeRecuperacion;
import mx.rutaluvianos.identidad.domain.modelo.CodigoDeRecuperacion;
import mx.rutaluvianos.identidad.domain.valor.CodigoDeRecuperacionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** {@link RepositorioCodigosDeRecuperacion} sobre {@code identidad.codigo_recuperacion} (V7). */
@Repository
public class RepositorioCodigosDeRecuperacionJpa implements RepositorioCodigosDeRecuperacion {

    private static final String BORRAR_DE_LA_PERSONA = """
            DELETE FROM CodigoDeRecuperacionFila c WHERE c.usuarioId = :usuarioId
            """;
    private static final String SIN_GASTAR = """
            SELECT c FROM CodigoDeRecuperacionFila c
            WHERE c.usuarioId = :usuarioId AND c.usadoEn IS NULL
            ORDER BY c.creadoEn, c.id
            """;
    // Un UPDATE condicionado: de dos peticiones con el mismo código solo una cambia una fila (S13).
    private static final String GASTAR = """
            UPDATE CodigoDeRecuperacionFila c SET c.usadoEn = :ahora
            WHERE c.id = :id AND c.usadoEn IS NULL
            """;

    private final MapeadorSegundoPaso mapeador = new MapeadorSegundoPaso();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional
    public void reemplazarTodos(UsuarioId usuarioId, List<CodigoDeRecuperacion> nuevos) {
        em.createQuery(BORRAR_DE_LA_PERSONA)
                .setParameter("usuarioId", usuarioId.valor())
                .executeUpdate();
        for (CodigoDeRecuperacion codigo : nuevos) {
            em.persist(mapeador.aFila(codigo));
        }
        em.flush();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CodigoDeRecuperacion> sinGastar(UsuarioId usuarioId) {
        return em.createQuery(SIN_GASTAR, CodigoDeRecuperacionFila.class)
                .setParameter("usuarioId", usuarioId.valor())
                .getResultList()
                .stream()
                .map(mapeador::aDominio)
                .toList();
    }

    @Override
    @Transactional
    public boolean gastar(CodigoDeRecuperacionId id, Instant ahora) {
        int filas = em.createQuery(GASTAR)
                .setParameter("ahora", ahora.truncatedTo(ChronoUnit.MICROS))
                .setParameter("id", id.valor())
                .executeUpdate();
        em.flush();
        return filas == 1;
    }
}
