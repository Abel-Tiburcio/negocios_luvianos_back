package mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio;

import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.application.port.salida.ControlDelPrimerAdmin;
import mx.rutaluvianos.identidad.domain.estado.EstadoRol;
import mx.rutaluvianos.identidad.domain.estado.Rol;

/**
 * Implementacion de {@link ControlDelPrimerAdmin} sobre PostgreSQL (docs/83 A3 y A4).
 *
 * <p><strong>El candado es un candado consultivo de PostgreSQL</strong> ({@code pg_advisory_xact_lock}):
 * lo toma la transaccion y lo suelta solo al confirmar o revertir, asi que nunca queda tomado por un
 * proceso que murio. Es SQL nativo porque JPQL no tiene esa funcion (AGENTS.md: «SQL nativo solo
 * cuando el tipo o la funcion de PostgreSQL no se expresa en JPQL»); su prueba es la carrera real de
 * dos procesos en {@code CrearAdminScriptTest} y de dos hilos en {@code CrearPrimerAdminCarreraTest}.</p>
 *
 * <p>{@code MANDATORY}: sin transaccion abierta falla en vez de tomar un candado que se soltaria al
 * instante y no protegeria nada.</p>
 */
@Repository
public class ControlDelPrimerAdminJpa implements ControlDelPrimerAdmin {

    /**
     * Llave del candado: un numero fijo y propio de este comando («RLPADM01»). No choca con otros
     * candados consultivos de la base porque nadie mas los usa; si alguno aparece, debe elegir otra.
     * {@code pg_advisory_xact_lock} devuelve {@code void}; el {@code count(*)} solo existe para que
     * Hibernate tenga una columna que leer.
     */
    public static final long LLAVE_DEL_CANDADO = 0x524C_5041_444D_3031L;

    private static final String TOMAR_CANDADO = """
            SELECT count(*) FROM (SELECT pg_advisory_xact_lock(?1)) AS candado
            """;

    private static final String CUENTA_DE_ADMINS = """
            SELECT COUNT(r) FROM UsuarioRolFila r
            WHERE r.rol = :admin AND r.estado IN :estados
            """;

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void tomarCandado() {
        em.createNativeQuery(TOMAR_CANDADO)
                .setParameter(1, LLAVE_DEL_CANDADO)
                .getSingleResult();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public boolean existeAdmin() {
        Long cuenta = em.createQuery(CUENTA_DE_ADMINS, Long.class)
                .setParameter("admin", Rol.ADMIN.codigo())
                .setParameter("estados", List.of(EstadoRol.ACTIVO, EstadoRol.SUSPENDIDO))
                .getSingleResult();
        return cuenta > 0;
    }
}
