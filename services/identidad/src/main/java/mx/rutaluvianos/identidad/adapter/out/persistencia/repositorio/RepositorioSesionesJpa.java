package mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio;

import mx.rutaluvianos.identidad.adapter.out.persistencia.soporte.VersionesOptimistas;
import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.SesionFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo.MapeadorSesion;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.valor.FamiliaDeSesiones;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;

/**
 * Implementacion del puerto {@link RepositorioSesiones} sobre PostgreSQL (docs/56 seccion 5c).
 *
 * <p>La transaccion se declara aqui: el borde transaccional es el adaptador. La busqueda es por el
 * hash del token porque el token en claro no existe en la base (docs/55 seccion 7).</p>
 */
@Repository
public class RepositorioSesionesJpa implements RepositorioSesiones {

    private static final String BUSCAR_POR_TOKEN =
            "SELECT s FROM SesionFila s WHERE s.tokenHash = :tokenHash";
    private static final String REVOCAR_VIGENTES = """
            UPDATE SesionFila s SET s.revocadaEn = :ahora, s.version = s.version + 1
            WHERE s.usuarioId = :usuarioId AND s.revocadaEn IS NULL
            """;
    private static final String REVOCAR_VIGENTES_MENOS_UNA = """
            UPDATE SesionFila s SET s.revocadaEn = :ahora, s.version = s.version + 1
            WHERE s.usuarioId = :usuarioId AND s.id <> :conservar AND s.revocadaEn IS NULL
            """;
    private static final String REVOCAR_FAMILIA = """
            UPDATE SesionFila s SET s.revocadaEn = :ahora, s.version = s.version + 1
            WHERE s.familia = :familia AND s.revocadaEn IS NULL
            """;

    private final MapeadorSesion mapeador = new MapeadorSesion();

    /** Versión que se entregó con cada sesión leída (decisión 158). */
    private final VersionesOptimistas versiones = new VersionesOptimistas();

    @PersistenceContext
    private EntityManager em;

    /**
     * Inserta la sesion o la actualiza si el id ya existe.
     *
     * <p><strong>Decision 156: guardar no resucita lo cerrado.</strong> Un cierre es un hecho y no
     * se deshace. Si la fila que ya esta en la base tiene {@code revocada_en}, ese valor se conserva
     * aunque el objeto que llega venga "abierto" (por ejemplo, una copia leida antes de
     * {@link #revocarTodasDe}): nunca se escribe {@code NULL} encima de una revocacion.</p>
     *
     * <p><strong>Decision 158: bloqueo optimista.</strong> Si la sesion viene de una lectura de
     * este repositorio y otra operacion escribio en medio, el guardado falla con
     * {@link ConcurrenciaEnConflicto} en vez de decidir a ciegas; si no hay version leida (sesion
     * nueva o reconstruida), se adopta la version actual de la fila. Ver
     * {@link VersionesOptimistas}.</p>
     */
    @Override
    @Transactional
    public void guardar(Sesion sesion) {
        SesionFila fila = mapeador.aFila(sesion);
        try {
            SesionFila existente = em.find(SesionFila.class, fila.getId());
            if (existente == null) {
                em.persist(fila);
                // Se vacia dentro de guardar: si el token_hash se repite, el UNIQUE falla aqui y no
                // en el commit, cuando ya no hay a quien avisar.
                em.flush();
                versiones.anotar(sesion, fila.getVersion());
            } else {
                // La fecha de cierre, una vez escrita, es historia: gane la que gane, no se pierde.
                if (existente.getRevocadaEn() != null) {
                    fila.setRevocadaEn(existente.getRevocadaEn());
                }
                // Lo mismo con la rotacion: un refresco ya reemplazado no vuelve a estar vivo.
                if (existente.getReemplazadaPor() != null) {
                    fila.setReemplazadaPor(existente.getReemplazadaPor());
                }
                Long leida = versiones.versionDe(sesion);
                fila.setVersion(leida != null ? leida : existente.getVersion());
                SesionFila gestionada = em.merge(fila);
                em.flush();
                versiones.anotar(sesion, gestionada.getVersion());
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

    @Override
    @Transactional(readOnly = true)
    public Optional<Sesion> buscarPorTokenHash(String tokenHash) {
        return em.createQuery(BUSCAR_POR_TOKEN, SesionFila.class)
                .setParameter("tokenHash", tokenHash)
                .setMaxResults(1)
                .getResultStream()
                .findFirst()
                .map(this::aDominioConVersion);
    }

    /**
     * Marca como revocadas todas las sesiones <strong>aun no revocadas</strong> de esa persona.
     * Una sesion vencida pero no revocada tambien se marca: asi el registro dice la verdad de que
     * ya no sirve. Las de otras personas no se tocan (el filtro es por {@code usuario_id}) y una
     * que ya estaba revocada conserva su fecha original de cierre.
     */
    @Override
    @Transactional
    public void revocarTodasDe(UsuarioId usuarioId, Instant ahora) {
        em.createQuery(REVOCAR_VIGENTES)
                .setParameter("ahora", micros(ahora))
                .setParameter("usuarioId", usuarioId.valor())
                .executeUpdate();
        em.flush();
    }

    /**
     * Igual que {@link #revocarTodasDe} pero deja viva la sesion {@code conservar} (la de quien acaba de
     * cambiar su contrasena, decision 269). El filtro por {@code usuario_id} sigue puesto: no se puede
     * usar para cerrar sesiones de otra persona aunque el {@code conservar} sea ajeno.
     */
    @Override
    @Transactional
    public void revocarTodasMenos(UsuarioId usuarioId, SesionId conservar, Instant ahora) {
        em.createQuery(REVOCAR_VIGENTES_MENOS_UNA)
                .setParameter("ahora", micros(ahora))
                .setParameter("usuarioId", usuarioId.valor())
                .setParameter("conservar", conservar.valor())
                .executeUpdate();
        em.flush();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Sesion> buscarPorId(SesionId id) {
        return Optional.ofNullable(em.find(SesionFila.class, id.valor()))
                .map(this::aDominioConVersion);
    }

    /**
     * Revoca todas las sesiones vivas de la familia en <strong>una sola escritura</strong>
     * (docs/71 §2.3): es la respuesta al reuso de un refresco ya rotado. Las que ya estaban
     * revocadas conservan su fecha; las de otras familias no se tocan.
     */
    @Override
    @Transactional
    public void revocarFamilia(FamiliaDeSesiones familia, Instant ahora) {
        em.createQuery(REVOCAR_FAMILIA)
                .setParameter("ahora", micros(ahora))
                .setParameter("familia", familia.valor())
                .executeUpdate();
        em.flush();
    }

    /** Fila -> dominio recordando la version entregada, para poder compararla al guardar. */
    private Sesion aDominioConVersion(SesionFila fila) {
        Sesion sesion = mapeador.aDominio(fila);
        versiones.anotar(sesion, fila.getVersion());
        return sesion;
    }

    /** Misma precision que el mapeador (decision 153): la fecha que se escribe es la que se lee. */
    private static Instant micros(Instant instante) {
        return instante == null ? null : instante.truncatedTo(ChronoUnit.MICROS);
    }
}
