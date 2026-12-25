package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ArticuloFila;
import mx.rutaluvianos.catalogo.application.port.salida.InventarioDeReservas;
import mx.rutaluvianos.catalogo.domain.error.StockInsuficiente;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.estado.EstadoProducto;
import mx.rutaluvianos.catalogo.domain.instantanea.ArticuloParaReservar;

/**
 * Lo que las reservas mueven del artículo, sobre PostgreSQL con JPA. Exige la transacción de servicio ({@code MANDATORY}).
 *
 * <p><strong>Orden fijo de candados:</strong> los artículos y los productos se piden con {@code ORDER BY id}; PostgreSQL toma el
 * candado de cada fila en el orden en que salen, así que dos pedidos con los mismos artículos en orden distinto los toman en el
 * mismo orden y no se interbloquean (docs/94 RV7). Los cambios son {@code UPDATE} de columnas concretas con su condición dentro
 * (no hay «leer, calcular y escribir» sin candado): la fila de {@code ArticuloFila} no escribe {@code stock_reservado}.</p>
 */
@Repository
public class InventarioDeReservasJpa implements InventarioDeReservas {

    private static final String ARTICULOS = """
            SELECT a FROM ArticuloFila a WHERE a.id IN :ids ORDER BY a.id
            """;

    private static final String PRODUCTOS_A_BLOQUEAR = """
            SELECT p.id FROM ProductoFila p WHERE p.id IN :ids ORDER BY p.id
            """;

    private static final String PRODUCTOS = """
            SELECT p.id, p.estado FROM ProductoFila p WHERE p.id IN :ids
            """;

    private static final String NEGOCIOS = """
            SELECT n.id, n.estado FROM NegocioFila n WHERE n.id IN :ids
            """;

    private static final String APARTAR = """
            UPDATE ArticuloFila a SET a.stockReservado = a.stockReservado + :cantidad, a.version = a.version + 1,
                   a.actualizadoEn = :ahora
            WHERE a.id = :id AND a.stock - a.stockReservado >= :cantidad
            """;

    private static final String SOLTAR = """
            UPDATE ArticuloFila a SET a.stockReservado = a.stockReservado - :cantidad, a.version = a.version + 1,
                   a.actualizadoEn = :ahora
            WHERE a.id = :id AND a.stockReservado >= :cantidad
            """;

    private static final String DESCONTAR = """
            UPDATE ArticuloFila a SET a.stock = a.stock - :cantidad, a.stockReservado = a.stockReservado - :cantidad,
                   a.version = a.version + 1, a.actualizadoEn = :ahora
            WHERE a.id = :id AND a.stockReservado >= :cantidad
            """;

    private static final String AGOTADOS = """
            SELECT p.id FROM ProductoFila p WHERE p.id IN :ids AND p.estado = 'AGOTADO'
            """;

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<ArticuloParaReservar> bloquearArticulos(Collection<UUID> articuloIds) {
        if (articuloIds.isEmpty()) {
            return List.of();
        }
        List<ArticuloFila> filas = em.createQuery(ARTICULOS, ArticuloFila.class)
                .setParameter("ids", articuloIds)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
        Map<UUID, String> productos = estados(PRODUCTOS, filas.stream().map(ArticuloFila::getProductoId).distinct().toList());
        Map<UUID, String> negocios = estados(NEGOCIOS, filas.stream().map(ArticuloFila::getNegocioId).distinct().toList());
        List<ArticuloParaReservar> articulos = new ArrayList<>();
        for (ArticuloFila fila : filas) {
            articulos.add(new ArticuloParaReservar(fila.getId(), fila.getNegocioId(), fila.getProductoId(),
                    EstadoDeNegocio.valueOf(negocios.get(fila.getNegocioId())),
                    EstadoProducto.valueOf(productos.get(fila.getProductoId())), fila.getStock(), fila.getStockReservado()));
        }
        return articulos;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void bloquearProductos(Collection<UUID> productoIds) {
        if (productoIds.isEmpty()) {
            return;
        }
        em.createQuery("SELECT p FROM ProductoFila p WHERE p.id IN :ids ORDER BY p.id",
                mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ProductoFila.class)
                .setParameter("ids", productoIds)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void apartar(UUID articuloId, int cantidad, Instant ahora) {
        if (cambiar(APARTAR, articuloId, cantidad, ahora) != 1) {
            throw new StockInsuficiente(articuloId);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void soltar(UUID articuloId, int cantidad, Instant ahora) {
        exigirUnaFila(cambiar(SOLTAR, articuloId, cantidad, ahora));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void descontar(UUID articuloId, int cantidad, Instant ahora) {
        exigirUnaFila(cambiar(DESCONTAR, articuloId, cantidad, ahora));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<UUID> productosAgotados(Collection<UUID> productoIds) {
        if (productoIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery(AGOTADOS, UUID.class).setParameter("ids", productoIds).getResultList();
    }

    private int cambiar(String jpql, UUID articuloId, int cantidad, Instant ahora) {
        return em.createQuery(jpql)
                .setParameter("id", articuloId)
                .setParameter("cantidad", cantidad)
                .setParameter("ahora", ahora)
                .executeUpdate();
    }

    /** Soltar o descontar más de lo apartado no pasa si las reservas están bien: es una base inconsistente, no un error de quien llamó. */
    private static void exigirUnaFila(int cambiadas) {
        if (cambiadas != 1) {
            throw new IllegalStateException("Lo apartado de un articulo no alcanza para lo que la reserva dice");
        }
    }

    private Map<UUID, String> estados(String jpql, List<UUID> ids) {
        Map<UUID, String> estados = new HashMap<>();
        for (Object[] fila : em.createQuery(jpql, Object[].class).setParameter("ids", ids).getResultList()) {
            estados.put((UUID) fila[0], (String) fila[1]);
        }
        return estados;
    }
}
