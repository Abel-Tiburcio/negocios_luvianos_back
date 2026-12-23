package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ArticuloFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo.MapeadorProducto;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte.TraductorDeFallosDeEscritura;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioArticulos;
import mx.rutaluvianos.catalogo.domain.error.ArticuloNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.SkuRepetido;
import mx.rutaluvianos.catalogo.domain.modelo.Articulo;

/**
 * Artículos sobre PostgreSQL con JPA. Exige la transacción del negocio ({@code MANDATORY}). Nunca escribe
 * {@code stock_reservado}. El SKU repetido (índice único por negocio) se traduce a {@link SkuRepetido}.
 */
@Repository
public class RepositorioArticulosJpa implements RepositorioArticulos {

    static final String INDICE_DE_SKU = "uq_articulo_sku";

    private static final String DE_PRODUCTO = """
            SELECT a FROM ArticuloFila a WHERE a.productoId = :productoId ORDER BY a.creadoEn, a.id
            """;

    private static final String DE_PRODUCTOS = """
            SELECT a FROM ArticuloFila a WHERE a.productoId IN :productoIds ORDER BY a.creadoEn, a.id
            """;

    private static final String SKU = """
            SELECT COUNT(a) FROM ArticuloFila a WHERE a.negocioId = :negocioId AND a.skuClave = :clave
            """;

    private static final String SKU_SALVO = """
            SELECT COUNT(a) FROM ArticuloFila a
            WHERE a.negocioId = :negocioId AND a.skuClave = :clave AND a.id <> :exceptoId
            """;

    private static final String UNIDADES = """
            SELECT COALESCE(SUM(a.stock), 0) FROM ArticuloFila a WHERE a.negocioId = :negocioId
            """;

    private static final String HAY_STOCK = """
            SELECT COUNT(a) FROM ArticuloFila a WHERE a.productoId = :productoId AND a.stock > 0
            """;

    private final MapeadorProducto mapeador = new MapeadorProducto();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void guardar(Articulo articulo) {
        try {
            em.persist(mapeador.aFilaNueva(articulo));
            em.flush();
        } catch (PersistenceException fallo) {
            throw traducir(fallo);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Articulo> buscar(UUID articuloId) {
        return Optional.ofNullable(em.find(ArticuloFila.class, articuloId)).map(mapeador::aDominio);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Articulo> listarDeProducto(UUID productoId) {
        return em.createQuery(DE_PRODUCTO, ArticuloFila.class).setParameter("productoId", productoId)
                .getResultList().stream().map(mapeador::aDominio).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Articulo> listarDeProductos(Collection<UUID> productoIds) {
        if (productoIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery(DE_PRODUCTOS, ArticuloFila.class).setParameter("productoIds", productoIds)
                .getResultList().stream().map(mapeador::aDominio).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Articulo actualizar(Articulo articulo) {
        ArticuloFila fila = em.find(ArticuloFila.class, articulo.id());
        if (fila == null) {
            throw new ArticuloNoEncontrado();
        }
        try {
            mapeador.copiarCambiable(articulo, fila);
            em.flush();
            // El disparador no cambia lo reservado, pero se relee para devolver lo que de verdad quedó en la base.
            em.refresh(fila);
            return mapeador.aDominio(fila);
        } catch (PersistenceException fallo) {
            throw traducir(fallo);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean existeSku(UUID negocioId, String sku, UUID exceptoId) {
        var consulta = exceptoId == null
                ? em.createQuery(SKU, Long.class)
                : em.createQuery(SKU_SALVO, Long.class).setParameter("exceptoId", exceptoId);
        return consulta.setParameter("negocioId", negocioId).setParameter("clave", mx.rutaluvianos.catalogo.domain.valor.SkuDeArticulo.clave(sku)).getSingleResult() > 0;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public long sumarUnidadesDelNegocio(UUID negocioId) {
        return em.createQuery(UNIDADES, Long.class).setParameter("negocioId", negocioId).getSingleResult();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean hayStock(UUID productoId) {
        return em.createQuery(HAY_STOCK, Long.class).setParameter("productoId", productoId).getSingleResult() > 0;
    }

    private static RuntimeException traducir(PersistenceException fallo) {
        for (Throwable actual = fallo; actual != null; actual = actual.getCause() == actual ? null : actual.getCause()) {
            if (actual instanceof org.hibernate.exception.ConstraintViolationException violacion
                    && INDICE_DE_SKU.equals(violacion.getConstraintName())) {
                return new SkuRepetido();
            }
        }
        return TraductorDeFallosDeEscritura.traducirVersion(fallo);
    }
}
