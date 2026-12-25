package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.application.port.salida.CandadoDePedido;

/**
 * El candado del pedido con un candado de aviso de PostgreSQL de TRANSACCIÓN ({@code pg_advisory_xact_lock}): lo toma una sola
 * transacción por pedido a la vez y se suelta solo al confirmar o revertir, nunca se queda pegado a la conexión del pool.
 *
 * <p><strong>Por qué SQL nativo:</strong> JPQL no tiene candados de aviso. La llave es el hash de 64 bits del texto del pedido
 * ({@code hashtextextended}); dos pedidos distintos con el mismo hash solo esperarían de más, nunca se mezclan.</p>
 */
@Component
public class CandadoDePedidoPostgres implements CandadoDePedido {

    private static final String CANDADO = """
            SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended(CAST(:pedido AS text), 0))) AS candado
            """;

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void tomar(UUID pedidoId) {
        em.createNativeQuery(CANDADO).setParameter("pedido", pedidoId.toString()).getSingleResult();
    }
}
