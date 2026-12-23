package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.CategoriaAutorizadaFila;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategoriasAutorizadas;
import mx.rutaluvianos.catalogo.domain.error.CategoriaYaAutorizada;
import mx.rutaluvianos.catalogo.domain.modelo.CategoriaAutorizada;

/** Categorías autorizadas sobre PostgreSQL con JPA. Exige la transacción del negocio (y la del admin para escribir). */
@Repository
public class RepositorioCategoriasAutorizadasJpa implements RepositorioCategoriasAutorizadas {

    static final String INDICE_UNICO = "uq_negocio_categoria_autorizada";

    private static final String IDS = """
            SELECT c.categoriaId FROM CategoriaAutorizadaFila c WHERE c.negocioId = :negocioId
            """;

    private static final String CONTAR = """
            SELECT COUNT(c) FROM CategoriaAutorizadaFila c WHERE c.negocioId = :negocioId AND c.categoriaId = :categoriaId
            """;

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Set<UUID> idsDe(UUID negocioId) {
        return new HashSet<>(em.createQuery(IDS, UUID.class).setParameter("negocioId", negocioId).getResultList());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean existe(UUID negocioId, UUID categoriaId) {
        return em.createQuery(CONTAR, Long.class)
                .setParameter("negocioId", negocioId)
                .setParameter("categoriaId", categoriaId)
                .getSingleResult() > 0;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void guardar(CategoriaAutorizada autorizada) {
        CategoriaAutorizadaFila fila = new CategoriaAutorizadaFila();
        fila.setId(autorizada.id());
        fila.setNegocioId(autorizada.negocioId());
        fila.setCategoriaId(autorizada.categoriaId());
        fila.setEvidenciaRef(autorizada.evidencia().texto());
        fila.setAutorizadoPor(autorizada.autorizadoPor());
        fila.setAutorizadoEn(autorizada.autorizadoEn().truncatedTo(java.time.temporal.ChronoUnit.MICROS));
        try {
            em.persist(fila);
            em.flush();
        } catch (PersistenceException fallo) {
            throw traducir(fallo);
        }
    }

    private static RuntimeException traducir(PersistenceException fallo) {
        for (Throwable actual = fallo; actual != null; actual = actual.getCause() == actual ? null : actual.getCause()) {
            if (actual instanceof org.hibernate.exception.ConstraintViolationException violacion
                    && INDICE_UNICO.equals(violacion.getConstraintName())) {
                return new CategoriaYaAutorizada();
            }
        }
        return fallo;
    }
}
