package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.application.dto.ArticuloInterno;
import mx.rutaluvianos.catalogo.application.port.salida.LectorDeArticulosInternos;

/**
 * La lectura interna de un artículo en UNA consulta. Solo pide las columnas que salen en la respuesta: <strong>el costo ni se lee
 * de la base</strong> ({@code ArticuloInterno} tampoco tiene dónde ponerlo).
 */
@Repository
public class LectorDeArticulosInternosJpa implements LectorDeArticulosInternos {

    private static final String ARTICULO = """
            SELECT a.id, a.negocioId, a.productoId, a.nombreArticulo, a.precioLista, a.moneda, a.unidadVenta,
                   p.estado, n.estado, a.stock - a.stockReservado
            FROM ArticuloFila a, ProductoFila p, NegocioFila n
            WHERE a.id = :id AND p.id = a.productoId AND n.id = a.negocioId
            """;

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ArticuloInterno> buscar(UUID articuloId) {
        List<Object[]> filas = em.createQuery(ARTICULO, Object[].class).setParameter("id", articuloId).getResultList();
        return filas.stream().findFirst().map(f -> {
            String estadoDelProducto = (String) f[7];
            String estadoDelNegocio = (String) f[8];
            boolean seVende = "ACTIVO".equals(estadoDelProducto) && "ACTIVO".equals(estadoDelNegocio);
            return new ArticuloInterno((UUID) f[0], (UUID) f[1], (UUID) f[2], (String) f[3], (BigDecimal) f[4], (String) f[5],
                    (String) f[6], seVende ? "ACTIVO" : "NO_DISPONIBLE", estadoDelProducto, estadoDelNegocio,
                    Math.max(0, ((Number) f[9]).intValue()));
        });
    }
}
