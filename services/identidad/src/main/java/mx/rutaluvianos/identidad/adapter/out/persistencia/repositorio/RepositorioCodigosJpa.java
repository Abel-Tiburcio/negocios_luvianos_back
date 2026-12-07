package mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio;

import mx.rutaluvianos.identidad.adapter.out.persistencia.soporte.VersionesOptimistas;
import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.CodigoAccesoFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo.MapeadorCodigoAcceso;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;

/**
 * Implementacion del puerto {@link RepositorioCodigos} sobre PostgreSQL (docs/56 seccion 5c).
 *
 * <p>{@code invalidarAnteriores} <strong>marca usado</strong>, no borra: un codigo usado es parte
 * del rastro de lo que se envio y ademas alimenta la cuenta de {@code contarEnviados}. Borrarlo
 * haria que el limite de envios se pudiera saltar pidiendo codigos seguidos.</p>
 */
@Repository
public class RepositorioCodigosJpa implements RepositorioCodigos {

    private static final String BUSCAR_VIGENTE = """
            SELECT c FROM CodigoAccesoFila c
            WHERE c.usuarioId = :usuarioId AND c.tipo = :tipo AND c.usadoEn IS NULL
            ORDER BY c.creadoEn DESC
            """;
    private static final String INVALIDAR_ANTERIORES = """
            UPDATE CodigoAccesoFila c SET c.usadoEn = :ahora, c.version = c.version + 1
            WHERE c.usuarioId = :usuarioId AND c.tipo = :tipo AND c.usadoEn IS NULL
            """;
    private static final String CONTAR_ENVIADOS = """
            SELECT COUNT(c) FROM CodigoAccesoFila c
            WHERE c.usuarioId = :usuarioId AND c.tipo = :tipo AND c.creadoEn >= :desde
            """;

    private final MapeadorCodigoAcceso mapeador = new MapeadorCodigoAcceso();

    /** Versión que se entregó con cada código leído (decisión 158). */
    private final VersionesOptimistas versiones = new VersionesOptimistas();

    @PersistenceContext
    private EntityManager em;

    /** El no usado mas reciente de ese usuario y tipo; los ya usados no se consultan. */
    @Override
    @Transactional(readOnly = true)
    public Optional<CodigoAcceso> buscarVigente(UsuarioId usuarioId, TipoCodigo tipo) {
        return em.createQuery(BUSCAR_VIGENTE, CodigoAccesoFila.class)
                .setParameter("usuarioId", usuarioId.valor())
                .setParameter("tipo", tipo)
                .setMaxResults(1)
                .getResultStream()
                .findFirst()
                .map(this::aDominioConVersion);
    }

    /**
     * Inserta el codigo o lo actualiza si el id ya existe.
     *
     * <p><strong>Decision 156: guardar no reabre lo cerrado.</strong> Si la fila ya tiene
     * {@code usado_en}, se conserva aunque el objeto que llega venga sin usar: un codigo usado no
     * vuelve a servir jamas. Ademas {@code intentos} nunca retrocede: se guarda el mayor entre lo
     * que hay en la base y lo que trae el objeto, para que una copia obsoleta no borre fallos ya
     * contados (que permitirian mas tiros de fuerza bruta de los permitidos).</p>
     *
     * <p><strong>Decision 158: bloqueo optimista.</strong> Si el codigo viene de una lectura de
     * este repositorio y otra operacion escribio en medio, el guardado falla con
     * {@link ConcurrenciaEnConflicto}; si no hay version leida (codigo nuevo o reconstruido), se
     * adopta la version actual de la fila. Ver {@link VersionesOptimistas}.</p>
     */
    @Override
    @Transactional
    public void guardar(CodigoAcceso codigo) {
        CodigoAccesoFila fila = mapeador.aFila(codigo);
        try {
            CodigoAccesoFila existente = em.find(CodigoAccesoFila.class, fila.getId());
            if (existente == null) {
                em.persist(fila);
                // Se vacia dentro de guardar para que el CHECK de tipo/intentos falle aqui y no en el commit.
                em.flush();
                versiones.anotar(codigo, fila.getVersion());
            } else {
                // Uso y conteo son historia: no se pierden por guardar una copia leida antes.
                if (existente.getUsadoEn() != null) {
                    fila.setUsadoEn(existente.getUsadoEn());
                }
                if (existente.getIntentos() > fila.getIntentos()) {
                    fila.setIntentos(existente.getIntentos());
                }
                Long leida = versiones.versionDe(codigo);
                fila.setVersion(leida != null ? leida : existente.getVersion());
                CodigoAccesoFila gestionada = em.merge(fila);
                em.flush();
                versiones.anotar(codigo, gestionada.getVersion());
            }
        } catch (OptimisticLockingFailureException error) {
            throw new ConcurrenciaEnConflicto();
        } catch (PersistenceException error) {
            if (VersionesOptimistas.esConflicto(error)) {
                throw new ConcurrenciaEnConflicto();
            }
            throw error;
        }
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

    /** Fila -> dominio recordando la version entregada, para poder compararla al guardar. */
    private CodigoAcceso aDominioConVersion(CodigoAccesoFila fila) {
        CodigoAcceso codigo = mapeador.aDominio(fila);
        versiones.anotar(codigo, fila.getVersion());
        return codigo;
    }

    /** Misma precision que el mapeador (decision 153). */
    private static Instant micros(Instant instante) {
        return instante == null ? null : instante.truncatedTo(ChronoUnit.MICROS);
    }
}
