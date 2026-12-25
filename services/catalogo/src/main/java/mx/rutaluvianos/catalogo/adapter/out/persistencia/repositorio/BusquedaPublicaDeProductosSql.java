package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte.ConstructorDeConsultaDeBusqueda;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte.ConstructorDeConsultaDeBusqueda.ConsultaSql;
import mx.rutaluvianos.catalogo.application.dto.PaginaDeProductos;
import mx.rutaluvianos.catalogo.application.dto.TarjetaDeProducto;
import mx.rutaluvianos.catalogo.application.port.salida.BusquedaPublicaDeProductos;
import mx.rutaluvianos.catalogo.application.soporte.BusquedaNoDisponible;
import mx.rutaluvianos.catalogo.domain.valor.ConsultaDeBusqueda;

/**
 * La búsqueda pública sobre PostgreSQL con SQL nativo (AGENTS.md: SQL nativo solo cuando JPQL no alcanza; aquí hacen falta una
 * función propia de plegado de acentos, {@code strpos}, {@code LATERAL} y un CTE). Exige la transacción pública ya abierta
 * ({@code MANDATORY}): sin la marca {@code app.publico} las políticas no dejan ver ni una fila.
 *
 * <p>Todo valor de la petición viaja como parámetro enlazado; el texto del SQL lo arma {@link ConstructorDeConsultaDeBusqueda}. Si la
 * base falla se lanza {@link BusquedaNoDisponible} SIN la excepción original: el mensaje de la base puede traer el valor buscado.
 * Cada lectura lleva un tope de tiempo ({@code statement_timeout} local a la transacción) y {@code jit = off} también local.
 *
 * <p><strong>Por qué se apaga el JIT (revisión H1):</strong> las políticas de lectura pública se copian dentro de la consulta y la
 * vuelven muy grande; PostgreSQL decidía compilarla con JIT (LLVM) y esa compilación tardaba de 5 a 60 segundos (más que la
 * consulta entera) y NO se puede cancelar, así que {@code statement_timeout} tampoco cortaba a tiempo. Sin JIT la misma consulta
 * tarda décimas de segundo y el tope sí corta.</p>
 */
@Repository
public class BusquedaPublicaDeProductosSql implements BusquedaPublicaDeProductos {

    private static final String FIJAR_TOPE_DE_TIEMPO = """
            SELECT set_config('statement_timeout', CAST(:milisegundos AS text), true),
                   set_config('jit', 'off', true)
            """;

    private final long milisegundosMaximos;

    @PersistenceContext
    private EntityManager em;

    public BusquedaPublicaDeProductosSql(@Value("${rutaluvianos.busqueda.tiempo-maximo}") Duration tiempoMaximo) {
        if (tiempoMaximo.isZero() || tiempoMaximo.isNegative()) {
            throw new IllegalArgumentException("El tiempo máximo de la búsqueda tiene que ser mayor que cero");
        }
        this.milisegundosMaximos = tiempoMaximo.toMillis();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Set<UUID> atributosFiltrables(Collection<UUID> atributoIds) {
        if (atributoIds.isEmpty()) {
            return Set.of();
        }
        try {
            fijarTope();
            Query consulta = em.createNativeQuery(ConstructorDeConsultaDeBusqueda.sqlDeAtributosFiltrables());
            consulta.setParameter("ids", new ArrayList<>(atributoIds));
            Set<UUID> filtrables = new HashSet<>();
            for (Object fila : consulta.getResultList()) {
                filtrables.add((UUID) fila);
            }
            return filtrables;
        } catch (RuntimeException fallo) {
            throw noDisponible(fallo);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public PaginaDeProductos buscar(ConsultaDeBusqueda consulta) {
        try {
            fijarTope();
            ConsultaSql consultaSql = ConstructorDeConsultaDeBusqueda.construir(consulta);
            Query query = em.createNativeQuery(consultaSql.sql());
            consultaSql.parametros().forEach(query::setParameter);
            List<?> filas = query.getResultList();
            long total = 0;
            List<TarjetaDeProducto> tarjetas = new ArrayList<>();
            for (Object crudo : filas) {
                Object[] fila = (Object[]) crudo;
                total = ((Number) fila[0]).longValue();
                if (fila[1] != null) {
                    tarjetas.add(tarjeta(fila));
                }
            }
            return new PaginaDeProductos(total, consulta.pagina(), consulta.tamano(), tarjetas);
        } catch (RuntimeException fallo) {
            throw noDisponible(fallo);
        }
    }

    private void fijarTope() {
        em.createNativeQuery(FIJAR_TOPE_DE_TIEMPO).setParameter("milisegundos", milisegundosMaximos).getSingleResult();
    }

    private static TarjetaDeProducto tarjeta(Object[] fila) {
        TarjetaDeProducto.Foto foto = fila[8] == null ? null : new TarjetaDeProducto.Foto((String) fila[8], (String) fila[9]);
        return new TarjetaDeProducto((UUID) fila[1], (String) fila[2], (UUID) fila[3], (BigDecimal) fila[6], (String) fila[7], true,
                (UUID) fila[4], (String) fila[5], foto);
    }

    /** Solo se conserva el SQLSTATE (5 caracteres que no dependen de lo pedido); la excepción original se descarta. */
    private static BusquedaNoDisponible noDisponible(RuntimeException fallo) {
        for (Throwable causa = fallo; causa != null; causa = causa.getCause() == causa ? null : causa.getCause()) {
            if (causa instanceof SQLException sql) {
                return new BusquedaNoDisponible(sql.getSQLState());
            }
        }
        return new BusquedaNoDisponible(null);
    }
}
