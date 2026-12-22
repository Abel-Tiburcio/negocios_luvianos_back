package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.NegocioFila;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;

/** Negocios sobre PostgreSQL con JPA; exige la transacción de negocio (ver {@link RepositorioProductosJpa}). */
@Repository
public class RepositorioNegociosJpa implements RepositorioNegocios {

    private static final String CONTAR = """
            SELECT COUNT(n) FROM NegocioFila n WHERE n.id = :negocioId
            """;

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean existe(UUID negocioId) {
        Long cuantos = em.createQuery(CONTAR, Long.class)
                .setParameter("negocioId", negocioId)
                .getSingleResult();
        return cuantos > 0;
    }
}
