package mx.rutaluvianos.identidad.adapter.out.persistencia;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.application.port.RepositorioCodigos;
import mx.rutaluvianos.identidad.domain.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.TipoCodigo;
import mx.rutaluvianos.identidad.domain.UsuarioId;

/**
 * Implementacion del puerto {@link RepositorioCodigos} sobre PostgreSQL (docs/56 seccion 5c).
 *
 * <p>{@code invalidarAnteriores} <strong>marca usado</strong>, no borra: un codigo usado es parte
 * del rastro de lo que se envio y ademas alimenta la cuenta de {@code contarEnviados}. Borrarlo
 * haria que el limite de envios se pudiera saltar pidiendo codigos seguidos.</p>
 */
@Repository
public class RepositorioCodigosJpa implements RepositorioCodigos {

    private static final String BUSCAR_VIGENTE =
            "SELECT c FROM CodigoAccesoJpa c "
                    + "WHERE c.usuarioId = :usuarioId AND c.tipo = :tipo AND c.usadoEn IS NULL "
                    + "ORDER BY c.creadoEn DESC";
    private static final String INVALIDAR_ANTERIORES =
            "UPDATE CodigoAccesoJpa c SET c.usadoEn = :ahora "
                    + "WHERE c.usuarioId = :usuarioId AND c.tipo = :tipo AND c.usadoEn IS NULL";
    private static final String CONTAR_ENVIADOS =
            "SELECT COUNT(c) FROM CodigoAccesoJpa c "
                    + "WHERE c.usuarioId = :usuarioId AND c.tipo = :tipo AND c.creadoEn >= :desde";

    private final MapeadorCodigoAcceso mapeador = new MapeadorCodigoAcceso();

    @PersistenceContext
    private EntityManager em;

    /** El no usado mas reciente de ese usuario y tipo; los ya usados no se consultan. */
    @Override
    @Transactional(readOnly = true)
    public Optional<CodigoAcceso> buscarVigente(UsuarioId usuarioId, TipoCodigo tipo) {
        return em.createQuery(BUSCAR_VIGENTE, CodigoAccesoJpa.class)
                .setParameter("usuarioId", usuarioId.valor())
                .setParameter("tipo", tipo)
                .setMaxResults(1)
                .getResultStream()
                .findFirst()
                .map(mapeador::aDominio);
    }

    @Override
    @Transactional
    public void guardar(CodigoAcceso codigo) {
        CodigoAccesoJpa fila = mapeador.aFila(codigo);
        if (em.find(CodigoAccesoJpa.class, fila.getId()) == null) {
            em.persist(fila);
        } else {
            em.merge(fila);
        }
        // Se vacia dentro de guardar para que el CHECK de tipo/intentos falle aqui y no en el commit.
        em.flush();
    }

    /**
     * Al pedir uno nuevo, los anteriores dejan de servir. Se marcan usados con la misma fecha en
     * que se pide el nuevo, en una sola sentencia, para que no queden dos codigos validos a la vez.
     */
    @Override
    @Transactional
    public void invalidarAnteriores(UsuarioId usuarioId, TipoCodigo tipo, Instant ahora) {
        em.createQuery(INVALIDAR_ANTERIORES)
                .setParameter("ahora", micros(ahora))
                .setParameter("usuarioId", usuarioId.valor())
                .setParameter("tipo", tipo)
                .executeUpdate();
        em.flush();
    }

    /** Cuenta por {@code creado_en >= desde}, incluyendo los ya usados o invalidados. */
    @Override
    @Transactional(readOnly = true)
    public int contarEnviados(UsuarioId usuarioId, TipoCodigo tipo, Instant desde) {
        Long enviados = em.createQuery(CONTAR_ENVIADOS, Long.class)
                .setParameter("usuarioId", usuarioId.valor())
                .setParameter("tipo", tipo)
                .setParameter("desde", micros(desde))
                .getSingleResult();
        return enviados.intValue();
    }

    /** Misma precision que el mapeador (decision 153). */
    private static Instant micros(Instant instante) {
        return instante == null ? null : instante.truncatedTo(ChronoUnit.MICROS);
    }
}
