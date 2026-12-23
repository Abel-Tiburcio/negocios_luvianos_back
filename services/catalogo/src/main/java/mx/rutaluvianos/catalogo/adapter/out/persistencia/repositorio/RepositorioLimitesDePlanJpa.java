package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.LimiteDePlanFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo.MapeadorProducto;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte.TraductorDeFallosDeEscritura;
import mx.rutaluvianos.catalogo.application.dto.ContadorDelPlan;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioLimitesDePlan;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;

/**
 * Límites del plan sobre PostgreSQL con JPA. Se leen con la transacción del negocio y se escriben con la del administrador sobre ese
 * negocio (la política de la base lo exige). El contador («12 de 40») sale en UNA consulta.
 */
@Repository
public class RepositorioLimitesDePlanJpa implements RepositorioLimitesDePlan {

    private static final String CONTADOR = """
            SELECT l.negocioId, l.maxProductos, l.maxUnidades,
                   (SELECT COUNT(p) FROM ProductoFila p WHERE p.negocioId = :negocioId),
                   (SELECT COALESCE(SUM(a.stock), 0) FROM ArticuloFila a WHERE a.negocioId = :negocioId)
            FROM NegocioFila n LEFT JOIN LimiteDePlanFila l ON l.negocioId = n.id
            WHERE n.id = :negocioId
            """;

    private final MapeadorProducto mapeador = new MapeadorProducto();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<LimiteDePlan> buscar(UUID negocioId) {
        return Optional.ofNullable(em.find(LimiteDePlanFila.class, negocioId)).map(mapeador::aDominio);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void guardarNuevo(LimiteDePlan limite) {
        try {
            em.persist(mapeador.aFilaNueva(limite));
            em.flush();
        } catch (PersistenceException fallo) {
            // Defensa: si aun asi alguien se adelanto con la misma llave primaria, es el mismo caso que una version desfasada.
            for (Throwable actual = fallo; actual != null; actual = actual.getCause() == actual ? null : actual.getCause()) {
                if (actual instanceof org.hibernate.exception.ConstraintViolationException violacion
                        && "pk_limite_de_plan_negocio".equals(violacion.getConstraintName())) {
                    throw new mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada();
                }
            }
            throw TraductorDeFallosDeEscritura.traducirVersion(fallo);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public LimiteDePlan actualizar(LimiteDePlan limite) {
        LimiteDePlanFila fila = em.find(LimiteDePlanFila.class, limite.negocioId());
        if (fila == null) {
            throw new NegocioNoEncontrado();
        }
        try {
            mapeador.copiarCambiable(limite, fila);
            em.flush();
            return mapeador.aDominio(fila);
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducirVersion(fallo);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public ContadorDelPlan contador(UUID negocioId) {
        Object[] f = em.createQuery(CONTADOR, Object[].class).setParameter("negocioId", negocioId).getResultList()
                .stream().findFirst().orElse(null);
        if (f == null) {
            return new ContadorDelPlan(0, 0, null, null, false);
        }
        return new ContadorDelPlan((Long) f[3], ((Number) f[4]).longValue(), (Integer) f[1], (Integer) f[2], f[0] != null);
    }
}
