package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ProductoFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo.MapeadorProducto;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;

/**
 * Productos sobre PostgreSQL con JPA. <strong>Exige una transacción ya abierta</strong>
 * ({@code MANDATORY}): la de {@code Transaccion.ejecutarEnNegocio}, que fija el negocio activo para
 * la RLS. Sin ella falla en vez de consultar sin contexto.
 *
 * <p>La consulta filtra por {@code negocio_id} <em>y</em> la base aplica su política: si alguien
 * quitara el filtro, la RLS seguiría devolviendo solo el negocio activo.</p>
 */
@Repository
public class RepositorioProductosJpa implements RepositorioProductos {

    private static final String LISTAR = """
            SELECT p FROM ProductoFila p
            WHERE p.negocioId = :negocioId
            ORDER BY p.creadoEn DESC, p.id
            """;

    private final MapeadorProducto mapeador = new MapeadorProducto();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void guardar(Producto producto) {
        em.persist(mapeador.aFila(producto));
        em.flush();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Producto> listarDelNegocio(UUID negocioId, int maximo) {
        return em.createQuery(LISTAR, ProductoFila.class)
                .setParameter("negocioId", negocioId)
                .setMaxResults(maximo)
                .getResultList()
                .stream()
                .map(mapeador::aDominio)
                .toList();
    }
}
