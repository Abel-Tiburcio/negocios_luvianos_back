package mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio;

import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.UsuarioRolFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo.MapeadorUsuarioRol;
import mx.rutaluvianos.identidad.adapter.out.persistencia.soporte.VersionesOptimistas;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.domain.estado.EstadoRol;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;
import mx.rutaluvianos.identidad.domain.error.RolYaAsignado;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Implementación del puerto {@link RepositorioRoles} sobre PostgreSQL (docs/69 §4 y §9, paso 4).
 *
 * <p>Vive en {@code adapter/out/persistencia}: puede usar JPA y Spring sin ensuciar el núcleo. La
 * transacción se declara <strong>aquí</strong>, no en el dominio ni en los casos de uso: el borde
 * transaccional es el adaptador (decisión 173/180).</p>
 *
 * <p>Cada método tiene <strong>su</strong> consulta visible como constante en text block (Java 21,
 * docs/65 §1): una consulta escondida dentro de un método largo no se puede revisar, y dos consultas
 * parecidas en el mismo archivo terminan divergiendo sin que nadie lo note.</p>
 *
 * <p><strong>Qué cuenta como vigente</strong> (docs/69 §6): {@code estado = ACTIVO}, ya empezada
 * ({@code desde <= ahora}) y sin vencer ({@code hasta} nulo o posterior). El borde es el mismo que el de
 * {@code AsignacionDeRol.estaVigente}: en el instante exacto del vencimiento ya no hay permiso.</p>
 */
@Repository
public class RepositorioRolesJpa implements RepositorioRoles {

    /**
     * Los roles que conceden permisos ahora mismo.
     *
     * <p>Es la consulta de cada petición (docs/69 §1) y la que decide {@code puedeVender}: por eso
     * filtra por estado y vigencia en la base y no en memoria. Ordenada de la más nueva a la más vieja
     * porque quien la usa casi siempre quiere «el rol actual» primero.</p>
     */
    private static final String VIGENTES_DE = """
            SELECT r FROM UsuarioRolFila r
            WHERE r.usuarioId = :usuarioId
              AND r.estado = :activo
              AND r.desde <= :ahora
              AND (r.hasta IS NULL OR r.hasta > :ahora)
            ORDER BY r.desde DESC
            """;

    /**
     * Quién manda en un negocio (docs/69 §7: {@code GET /v1/negocios/{negocioId}/roles}).
     *
     * <p>Filtra por {@code negocio_id} y no por ámbito: esa columna es exactamente la frontera entre
     * negocios, así que dos negocios distintos no se pueden mezclar ni con un {@code OR} mal escrito.</p>
     */
    private static final String DE_UN_NEGOCIO = """
            SELECT r FROM UsuarioRolFila r
            WHERE r.negocioId = :negocioId
              AND r.estado = :activo
              AND r.desde <= :ahora
              AND (r.hasta IS NULL OR r.hasta > :ahora)
            ORDER BY r.rol ASC, r.desde DESC
            """;

    /** Índices que significan «esa persona ya tiene ese rol activo» (regla 6, docs/69 §6). */
    private static final String RESTRICCION_VIGENTE = "uq_usuario_rol_vigente";

    /** Mismo mensaje que arma el agregado para no cambiar lo que ve la persona. */
    private static final String MENSAJE_YA_ASIGNADO =
            "Esa persona ya tiene ese rol en ese ámbito";

    private final MapeadorUsuarioRol mapeador = new MapeadorUsuarioRol();

    @PersistenceContext
    private EntityManager em;

    /**
     * Inserta si el id no existe y actualiza si ya existe (revocar es un {@code UPDATE}, no un borrado:
     * regla 7).
     *
     * <p><strong>Bloqueo optimista (decisión 158):</strong> la versión viene del agregado, que la
     * recibió al leerse. Si otra petición escribió en medio, el {@code UPDATE ... WHERE version = ?}
     * afecta cero filas y el guardado falla con {@link ConcurrenciaEnConflicto} en vez de pisar la
     * revocación ajena. Después de escribir se anota la versión resultante en el agregado para que un
     * segundo guardado en la misma transacción no choque contra sí mismo.</p>
     *
     * <p><strong>Índice parcial:</strong> si dos peticiones asignan el mismo rol a la vez, la segunda
     * choca contra {@code uq_usuario_rol_vigente} y se traduce a {@link RolYaAsignado} (409 de negocio),
     * no a un 500. El agregado ya lo comprueba antes; esto cubre la carrera.</p>
     */
    @Override
    @Transactional
    public void guardar(AsignacionDeRol asignacion) {
        UsuarioRolFila fila = mapeador.aFila(asignacion);
        try {
            UsuarioRolFila existente = em.find(UsuarioRolFila.class, fila.getId());
            if (existente == null) {
                em.persist(fila);
                // Se vacía aquí para que un CHECK de la base falle dentro de guardar y no en el commit.
                em.flush();
                asignacion.anotarVersion(fila.getVersion());
            } else {
                UsuarioRolFila gestionada = em.merge(fila);
                em.flush();
                asignacion.anotarVersion(gestionada.getVersion());
            }
        } catch (PersistenceException | DataIntegrityViolationException error) {
            if (VersionesOptimistas.esConflicto(error)) {
                throw new ConcurrenciaEnConflicto();
            }
            throw traducirDuplicado(error);
        } catch (OptimisticLockingFailureException error) {
            throw new ConcurrenciaEnConflicto();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AsignacionDeRol> buscarPorId(AsignacionDeRolId id) {
        return Optional.ofNullable(em.find(UsuarioRolFila.class, id.valor()))
                .map(mapeador::aDominio);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AsignacionDeRol> vigentesDe(UsuarioId usuarioId, Instant ahora) {
        return leerVigentes(usuarioId, ahora);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AsignacionDeRol> deUnNegocio(UUID negocioId, Instant ahora) {
        if (negocioId == null) {
            return List.of();
        }
        return em.createQuery(DE_UN_NEGOCIO, UsuarioRolFila.class)
                .setParameter("negocioId", negocioId)
                .setParameter("activo", EstadoRol.ACTIVO)
                .setParameter("ahora", ahora)
                .getResultStream()
                .map(mapeador::aDominio)
                .toList();
    }

    /**
     * Revoca todas las vigentes de la persona (regla 8: la baja revoca en la misma transacción).
     *
     * <p>Pasa por {@code revocar(ahora)} del agregado, una por una, en vez de un {@code UPDATE} masivo:
     * así la regla 7 —dejar {@code REVOCADO} y la fecha de fin— vive en un solo sitio, el bloqueo
     * optimista sigue funcionando y el número de filas es pequeño (unas pocas por persona, docs/69 §1).</p>
     */
    @Override
    @Transactional
    public int revocarTodasDe(UsuarioId usuarioId, Instant ahora) {
        List<AsignacionDeRol> vigentes = leerVigentes(usuarioId, ahora);
        if (vigentes.isEmpty()) {
            return 0;
        }
        List<AsignacionDeRol> revocadas = new ArrayList<>(vigentes.size());
        for (AsignacionDeRol asignacion : vigentes) {
            asignacion.revocar(ahora);
            revocadas.add(asignacion);
        }
        try {
            for (AsignacionDeRol asignacion : revocadas) {
                em.merge(mapeador.aFila(asignacion));
            }
            em.flush();
        } catch (PersistenceException | DataIntegrityViolationException error) {
            if (VersionesOptimistas.esConflicto(error)) {
                throw new ConcurrenciaEnConflicto();
            }
            throw error;
        } catch (OptimisticLockingFailureException error) {
            throw new ConcurrenciaEnConflicto();
        }
        return revocadas.size();
    }

    /** La consulta {@link #VIGENTES_DE}, compartida por los dos métodos que la necesitan. */
    private List<AsignacionDeRol> leerVigentes(UsuarioId usuarioId, Instant ahora) {
        if (usuarioId == null || ahora == null) {
            return List.of();
        }
        return em.createQuery(VIGENTES_DE, UsuarioRolFila.class)
                .setParameter("usuarioId", usuarioId.valor())
                .setParameter("activo", EstadoRol.ACTIVO)
                .setParameter("ahora", ahora)
                .getResultStream()
                .map(mapeador::aDominio)
                .toList();
    }

    /**
     * Una violación de unicidad contra {@code uq_usuario_rol_vigente} (o su gemelo para los roles sin
     * negocio) es la regla 6 vista desde la base: la persona ya tiene ese rol activo. Se devuelve como
     * error de negocio; cualquier otra violación se relanza sin tocar.
     */
    private static RuntimeException traducirDuplicado(RuntimeException error) {
        if (!esViolacionDeUnicidad(error)) {
            return error;
        }
        String restriccion = restriccionViolada(error);
        if (restriccion != null && restriccion.startsWith(RESTRICCION_VIGENTE)) {
            return new RolYaAsignado(MENSAJE_YA_ASIGNADO);
        }
        return error;
    }

    /** SQLSTATE 23505 es la violación de unicidad de PostgreSQL (docs/56 §9). */
    private static boolean esViolacionDeUnicidad(Throwable error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                return true;
            }
        }
        return error instanceof ConstraintViolationException;
    }

    /**
     * Nombre del índice violado. Hibernate 6 no siempre lo rellena, así que también se busca en el
     * mensaje de PostgreSQL, que lo incluye.
     */
    private static String restriccionViolada(Throwable error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof ConstraintViolationException violacion
                    && violacion.getConstraintName() != null) {
                return violacion.getConstraintName();
            }
            String mensaje = causa.getMessage();
            if (mensaje != null && mensaje.contains(RESTRICCION_VIGENTE)) {
                return RESTRICCION_VIGENTE;
            }
        }
        return null;
    }
}
