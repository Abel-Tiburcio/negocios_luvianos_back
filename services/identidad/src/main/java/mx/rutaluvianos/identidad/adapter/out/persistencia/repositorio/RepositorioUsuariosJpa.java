package mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio;

import mx.rutaluvianos.identidad.adapter.out.persistencia.soporte.VersionesOptimistas;
import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.UsuarioFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo.MapeadorUsuario;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;
import mx.rutaluvianos.identidad.domain.error.CorreoYaRegistrado;
import mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado;

/**
 * Implementacion del puerto {@link RepositorioUsuarios} sobre PostgreSQL (docs/56 seccion 5b).
 *
 * <p>Vive en {@code adapter/out/persistencia}: puede usar JPA y Spring sin ensuciar el nucleo.
 * La transaccion se declara <strong>aqui</strong>, no en el dominio ni en los casos de uso: el
 * borde transaccional es el adaptador.</p>
 *
 * <p>{@code buscarPorTelefono} y {@code existeTelefono} <strong>ignoran las cuentas dadas de
 * baja</strong>, como manda docs/39 seccion 3 bis: al darse de baja la persona libera su numero.
 * El correo, en cambio, se compara siempre: sigue siendo la llave de la cuenta aunque este de
 * baja, y {@code citext} lo hace sin distinguir mayusculas.</p>
 */
@Repository
public class RepositorioUsuariosJpa implements RepositorioUsuarios {

    // El correo es citext. Compararlo contra un parametro varchar hace que PostgreSQL
    // resuelva el operador como text = text y vuelva a distinguir mayusculas; el CAST
    // explicito obliga a usar el operador de citext (docs/39 seccion 2).
    private static final String SELECT_POR_CORREO =
            "SELECT * FROM identidad.usuario WHERE correo = CAST(? AS citext)";
    private static final String SELECT_POR_TELEFONO_VIGENTE =
            "SELECT u FROM UsuarioFila u WHERE u.telefono = :telefono AND u.estado <> :baja";
    private static final String CUENTA_POR_CORREO =
            "SELECT count(*) FROM identidad.usuario WHERE correo = CAST(? AS citext)";
    private static final String CUENTA_POR_TELEFONO_VIGENTE =
            "SELECT COUNT(u) FROM UsuarioFila u WHERE u.telefono = :telefono AND u.estado <> :baja";

    /**
     * Nombres de las restricciones que se traducen a un error de negocio (decision 154). El resto
     * de violaciones de la base se relanza tal cual: no son algo que la persona pueda corregir.
     */
    private static final String RESTRICCION_CORREO = "uq_usuario_correo";
    private static final String RESTRICCION_TELEFONO = "uq_usuario_telefono_activo";

    /** Mismo mensaje que usa {@code RegistrarUsuario} para no cambiar lo que ve la persona. */
    private static final String MENSAJE_CORREO =
            "Si ese correo está registrado, te enviamos un mensaje";
    private static final String MENSAJE_TELEFONO = "Ese teléfono ya tiene una cuenta";

    private final MapeadorUsuario mapeador = new MapeadorUsuario();

    /** Versión que se entregó con cada agregado leído (decisión 158). */
    private final VersionesOptimistas versiones = new VersionesOptimistas();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Optional<Usuario> buscarPorCorreo(Correo correo) {
        @SuppressWarnings("unchecked")
        List<UsuarioFila> filas = em.createNativeQuery(SELECT_POR_CORREO, UsuarioFila.class)
                .setParameter(1, correo.valor())
                .setMaxResults(1)
                .getResultList();
        return filas.stream().findFirst().map(this::aDominioConVersion);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Usuario> buscarPorTelefono(Telefono telefono) {
        return em.createQuery(SELECT_POR_TELEFONO_VIGENTE, UsuarioFila.class)
                .setParameter("telefono", telefono.valor())
                .setParameter("baja", EstadoUsuario.BAJA)
                .setMaxResults(1)
                .getResultStream()
                .findFirst()
                .map(this::aDominioConVersion);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Usuario> buscarPorId(UsuarioId id) {
        return Optional.ofNullable(em.find(UsuarioFila.class, id.valor()))
                .map(this::aDominioConVersion);
    }

    /**
     * Inserta si el id no existe y actualiza si ya existe: guardar dos veces la misma cuenta no
     * puede duplicar la fila. {@code merge} sobre una fila que ya esta en la base hace UPDATE con
     * la llave primaria, no INSERT.
     *
     * <p>Decision 154: una carrera de dos registros con el mismo correo o telefono ya no termina
     * en un error 500. La violacion de unicidad se traduce a {@link CorreoYaRegistrado} o
     * {@link TelefonoYaRegistrado}, que son errores de negocio; cualquier otra violacion se
     * relanza sin tocar.</p>
     *
     * <p><strong>Decision 156 aplicada a la cuenta:</strong> guardar una copia obsoleta no puede
     * resucitar una cuenta cerrada. Si la fila ya esta {@code BAJA}, se conserva el estado y todo
     * su rastro (fecha, motivo y la anonimizacion de nombre y telefono): la baja es terminal
     * ({@link EstadoUsuario#esTerminal()}). Si esta {@code BLOQUEADO} y el objeto que llega no la
     * esta dando de baja, se conserva el bloqueo con su fecha y motivo. <strong>La
     * {@code suspension} no se conserva</strong>: {@code reactivar} la borra a proposito y
     * conservarla impediria reactivar (ademas de romper
     * {@code chk_usuario_suspension_coherente}).</p>
     *
     * <p><strong>Decision 158: bloqueo optimista.</strong> La version la maneja JPA y el dominio
     * no la conoce (docs/56 §10.1). La regla de este adaptador es:</p>
     * <ul>
     *   <li>Si el agregado viene de una lectura de <strong>este</strong> repositorio, se guarda
     *       con la version que se le entrego. Si otra operacion escribio en medio, el
     *       {@code UPDATE ... WHERE version = ?} afecta cero filas y el guardado falla con
     *       {@link ConcurrenciaEnConflicto}: una copia obsoleta ya no puede revertir
     *       {@code contrasena_hash} ni bajar el monto.</li>
     *   <li>Si el agregado no viene de una lectura de este repositorio (alta nueva, o un objeto
     *       reconstruido por otra via), no hay version que comparar: se adopta la version actual
     *       de la fila antes del {@code merge}. Sin version leida no se puede inventar un
     *       conflicto; si la fila no existe es un {@code INSERT} en version 0.</li>
     * </ul>
     * <p>El choque se traduce a {@link ConcurrenciaEnConflicto} (409) para que la aplicacion no
     * dependa de una excepcion de JPA.</p>
     */
    @Override
    @Transactional
    public void guardar(Usuario usuario) {
        UsuarioFila fila = mapeador.aFila(usuario);
        try {
            UsuarioFila existente = em.find(UsuarioFila.class, fila.getId());
            if (existente == null) {
                em.persist(fila);
                // Se vacia aqui para que un CHECK de la base falle dentro de guardar y no en el commit.
                em.flush();
                versiones.anotar(usuario, fila.getVersion());
            } else {
                conservarCierres(existente, fila);
                fila.setVersion(versionParaGuardar(usuario, existente));
                // merge devuelve la instancia gestionada: su version es la que quedo escrita.
                UsuarioFila gestionada = em.merge(fila);
                em.flush();
                versiones.anotar(usuario, gestionada.getVersion());
            }
        } catch (PersistenceException | DataIntegrityViolationException error) {
            if (VersionesOptimistas.esConflicto(error)) {
                throw new ConcurrenciaEnConflicto();
            }
            throw traducirViolacionDeUnicidad(error);
        } catch (OptimisticLockingFailureException error) {
            throw new ConcurrenciaEnConflicto();
        }
    }

    /**
     * Version con la que se escribe la fila: la que se entrego junto con el agregado si vino de una
     * lectura de este repositorio; si no, la actual de la fila (no hay nada que comparar).
     */
    private long versionParaGuardar(Usuario usuario, UsuarioFila existente) {
        Long leida = versiones.versionDe(usuario);
        return leida != null ? leida : existente.getVersion();
    }

    /** Fila -> dominio recordando la version entregada, para poder compararla al guardar. */
    private Usuario aDominioConVersion(UsuarioFila fila) {
        Usuario usuario = mapeador.aDominio(fila);
        versiones.anotar(usuario, fila.getVersion());
        return usuario;
    }

    /**
     * Devuelve al objeto entrante lo que ya estaba cerrado en la base y el no puede reabrir.
     *
     * <p>En una {@code BAJA} se copia tambien el nombre y el telefono anonimizados: si solo se
     * conservara la fecha, la fila quedaria dada de baja con los datos reales de la persona y el
     * telefono volveria a chocar con el indice parcial. En un {@code BLOQUEADO} se conserva el
     * estado salvo que la transicion legitima sea la baja ({@code BLOQUEADO -> BAJA}).</p>
     */
    private static void conservarCierres(UsuarioFila existente, UsuarioFila entrante) {
        if (existente.getEstado() == EstadoUsuario.BAJA
                && entrante.getEstado() != EstadoUsuario.BAJA) {
            entrante.setEstado(EstadoUsuario.BAJA);
            entrante.setBajaEn(existente.getBajaEn());
            entrante.setBajaMotivo(existente.getBajaMotivo());
            entrante.setNombre(existente.getNombre());
            entrante.setApellidos(existente.getApellidos());
            entrante.setTelefono(existente.getTelefono());
            entrante.setCorreoPendiente(existente.getCorreoPendiente());
            entrante.setCorreoPendienteVerificacionEn(
                    existente.getCorreoPendienteVerificacionEn());
        }
        if (existente.getBloqueadoEn() != null
                && entrante.getEstado() != EstadoUsuario.BAJA
                && entrante.getBloqueadoEn() == null) {
            entrante.setEstado(EstadoUsuario.BLOQUEADO);
            entrante.setBloqueadoEn(existente.getBloqueadoEn());
            entrante.setBloqueoMotivo(existente.getBloqueoMotivo());
        }
    }

    /**
     * Si el error viene de {@code uq_usuario_correo} o {@code uq_usuario_telefono_activo}, lo
     * convierte en el error de negocio que la persona puede entender; si no, devuelve el original
     * para relanzarlo.
     */
    private static RuntimeException traducirViolacionDeUnicidad(RuntimeException error) {
        if (!esViolacionDeUnicidad(error)) {
            return error;
        }
        String restriccion = restriccionViolada(error);
        if (RESTRICCION_CORREO.equals(restriccion)) {
            return new CorreoYaRegistrado(MENSAJE_CORREO);
        }
        if (RESTRICCION_TELEFONO.equals(restriccion)) {
            return new TelefonoYaRegistrado(MENSAJE_TELEFONO);
        }
        return error;
    }

    /** SQLSTATE 23505 es la violacion de unicidad de PostgreSQL (docs/56 seccion 9). */
    private static boolean esViolacionDeUnicidad(Throwable error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                return true;
            }
        }
        return error instanceof ConstraintViolationException;
    }

    /**
     * Nombre de la restriccion. Hibernate 6 no siempre lo rellena, asi que tambien se busca en el
     * mensaje de PostgreSQL, que siempre lo incluye entre comillas.
     */
    private static String restriccionViolada(Throwable error) {
        String nombre = null;
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof ConstraintViolationException violacion
                    && violacion.getConstraintName() != null) {
                nombre = violacion.getConstraintName();
            }
            String mensaje = causa.getMessage();
            if (mensaje != null) {
                if (mensaje.contains(RESTRICCION_CORREO)) {
                    return RESTRICCION_CORREO;
                }
                if (mensaje.contains(RESTRICCION_TELEFONO)) {
                    return RESTRICCION_TELEFONO;
                }
            }
        }
        return nombre;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existeCorreo(Correo correo) {
        Number cuentas = (Number) em.createNativeQuery(CUENTA_POR_CORREO)
                .setParameter(1, correo.valor())
                .getSingleResult();
        return cuentas.longValue() > 0;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existeTelefono(Telefono telefono) {
        Long cuentas = em.createQuery(CUENTA_POR_TELEFONO_VIGENTE, Long.class)
                .setParameter("telefono", telefono.valor())
                .setParameter("baja", EstadoUsuario.BAJA)
                .getSingleResult();
        return cuentas > 0;
    }
}
