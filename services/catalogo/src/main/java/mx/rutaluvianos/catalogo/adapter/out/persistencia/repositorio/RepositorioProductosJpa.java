package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ProductoFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo.MapeadorProducto;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte.TraductorDeFallosDeEscritura;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.domain.error.ProductoNoEncontrado;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;

/**
 * Productos sobre PostgreSQL con JPA. <strong>Exige una transacción ya abierta</strong> ({@code MANDATORY}): la de
 * {@code Transaccion.ejecutarEnNegocio}, que fija el negocio activo para la RLS. Sin ella falla en vez de consultar sin contexto.
 *
 * <p>Toda consulta filtra por {@code negocio_id} <em>y</em> la base aplica su política: si alguien quitara el filtro, la RLS
 * seguiría devolviendo solo el negocio activo.</p>
 */
@Repository
public class RepositorioProductosJpa implements RepositorioProductos {

    private static final String LISTAR = """
            SELECT p FROM ProductoFila p
            WHERE p.negocioId = :negocioId
            ORDER BY p.creadoEn DESC, p.id
            """;

    private static final String CONTAR = """
            SELECT COUNT(p) FROM ProductoFila p WHERE p.negocioId = :negocioId
            """;

    private final MapeadorProducto mapeador = new MapeadorProducto();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void guardar(Producto producto) {
        try {
            em.persist(mapeador.aFilaNueva(producto));
            em.flush();
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducirVersion(fallo);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Producto> buscar(UUID productoId) {
        return Optional.ofNullable(em.find(ProductoFila.class, productoId)).map(mapeador::aDominio);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Producto> releer(UUID productoId) {
        ProductoFila fila = em.find(ProductoFila.class, productoId);
        if (fila == null) {
            return Optional.empty();
        }
        em.refresh(fila);
        return Optional.of(mapeador.aDominio(fila));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Producto actualizar(Producto producto) {
        ProductoFila fila = em.find(ProductoFila.class, producto.id());
        if (fila == null) {
            throw new ProductoNoEncontrado();
        }
        try {
            mapeador.copiarCambiable(producto, fila);
            em.flush();
            return mapeador.aDominio(fila);
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducirVersion(fallo);
        }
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

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public long contarDelNegocio(UUID negocioId) {
        return em.createQuery(CONTAR, Long.class).setParameter("negocioId", negocioId).getSingleResult();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Producto registrarCambioDeFotos(UUID productoId, Long versionEsperada, java.time.Instant ahora) {
        ProductoFila fila = em.find(ProductoFila.class, productoId);
        if (fila == null) {
            throw new ProductoNoEncontrado();
        }
        if (versionEsperada != null && fila.getVersion() != versionEsperada.longValue()) {
            throw new mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada();
        }
        try {
            // La versión sube SIEMPRE (aunque el reloj no cambie la fecha): quien leyó antes recibe 409. Un UPDATE directo
            // evita que la cuenta en memoria y la de la base se desfasen.
            em.createQuery("""
                    UPDATE ProductoFila p SET p.version = p.version + 1, p.actualizadoEn = :ahora WHERE p.id = :id
                    """).setParameter("ahora", ahora.truncatedTo(java.time.temporal.ChronoUnit.MICROS))
                    .setParameter("id", productoId).executeUpdate();
            em.refresh(fila);
            return mapeador.aDominio(fila);
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducirVersion(fallo);
        }
    }
}
