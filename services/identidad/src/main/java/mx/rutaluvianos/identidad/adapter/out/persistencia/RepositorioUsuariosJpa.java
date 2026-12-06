package mx.rutaluvianos.identidad.adapter.out.persistencia;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.application.port.RepositorioUsuarios;
import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.Telefono;
import mx.rutaluvianos.identidad.domain.Usuario;
import mx.rutaluvianos.identidad.domain.UsuarioId;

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
            "SELECT u FROM UsuarioJpa u WHERE u.telefono = :telefono AND u.estado <> :baja";
    private static final String CUENTA_POR_CORREO =
            "SELECT count(*) FROM identidad.usuario WHERE correo = CAST(? AS citext)";
    private static final String CUENTA_POR_TELEFONO_VIGENTE =
            "SELECT COUNT(u) FROM UsuarioJpa u WHERE u.telefono = :telefono AND u.estado <> :baja";

    private final MapeadorUsuario mapeador = new MapeadorUsuario();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Optional<Usuario> buscarPorCorreo(Correo correo) {
        @SuppressWarnings("unchecked")
        List<UsuarioJpa> filas = em.createNativeQuery(SELECT_POR_CORREO, UsuarioJpa.class)
                .setParameter(1, correo.valor())
                .setMaxResults(1)
                .getResultList();
        return filas.stream().findFirst().map(mapeador::aDominio);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Usuario> buscarPorTelefono(Telefono telefono) {
        return em.createQuery(SELECT_POR_TELEFONO_VIGENTE, UsuarioJpa.class)
                .setParameter("telefono", telefono.valor())
                .setParameter("baja", EstadoUsuario.BAJA)
                .setMaxResults(1)
                .getResultStream()
                .findFirst()
                .map(mapeador::aDominio);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Usuario> buscarPorId(UsuarioId id) {
        return Optional.ofNullable(em.find(UsuarioJpa.class, id.valor()))
                .map(mapeador::aDominio);
    }

    /**
     * Inserta si el id no existe y actualiza si ya existe: guardar dos veces la misma cuenta no
     * puede duplicar la fila. {@code merge} sobre una fila que ya esta en la base hace UPDATE con
     * la llave primaria, no INSERT.
     */
    @Override
    @Transactional
    public void guardar(Usuario usuario) {
        UsuarioJpa fila = mapeador.aFila(usuario);
        if (em.find(UsuarioJpa.class, fila.getId()) == null) {
            em.persist(fila);
        } else {
            em.merge(fila);
        }
        // Se vacia aqui para que un CHECK de la base falle dentro de guardar y no en el commit.
        em.flush();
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
