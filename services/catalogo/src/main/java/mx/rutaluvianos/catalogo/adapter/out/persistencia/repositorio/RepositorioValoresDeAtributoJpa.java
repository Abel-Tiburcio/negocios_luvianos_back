package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ValorAtributoFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo.MapeadorProducto;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioValoresDeAtributo;
import mx.rutaluvianos.catalogo.domain.modelo.ValorDeAtributo;

/** Valores de atributo sobre PostgreSQL con JPA. Solo se fijan (agregar o cambiar): no hay borrado. Exige la transacción del negocio. */
@Repository
public class RepositorioValoresDeAtributoJpa implements RepositorioValoresDeAtributo {

    private static final String DEL_PRODUCTO = """
            SELECT v FROM ValorAtributoFila v WHERE v.productoId = :productoId ORDER BY v.creadoEn, v.id
            """;

    private static final String DE_ARTICULOS = """
            SELECT v FROM ValorAtributoFila v
            WHERE v.articuloId IN (SELECT a.id FROM ArticuloFila a WHERE a.productoId = :productoId)
            ORDER BY v.creadoEn, v.id
            """;

    private static final String DE_DUENO_PRODUCTO = """
            SELECT v FROM ValorAtributoFila v WHERE v.productoId = :duenoId AND v.atributoId IN :atributoIds
            """;

    private static final String DE_DUENO_ARTICULO = """
            SELECT v FROM ValorAtributoFila v WHERE v.articuloId = :duenoId AND v.atributoId IN :atributoIds
            """;

    private final MapeadorProducto mapeador = new MapeadorProducto();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void fijarDeProducto(UUID negocioId, UUID productoId, List<ValorDeAtributo> valores, Instant ahora) {
        fijar(negocioId, productoId, true, valores, ahora, DE_DUENO_PRODUCTO);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void fijarDeArticulo(UUID negocioId, UUID articuloId, List<ValorDeAtributo> valores, Instant ahora) {
        fijar(negocioId, articuloId, false, valores, ahora, DE_DUENO_ARTICULO);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<ValorDeAtributo> deProducto(UUID productoId) {
        return em.createQuery(DEL_PRODUCTO, ValorAtributoFila.class).setParameter("productoId", productoId)
                .getResultList().stream().map(mapeador::aDominio).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<UUID, List<ValorDeAtributo>> deArticulosDelProducto(UUID productoId) {
        Map<UUID, List<ValorDeAtributo>> porArticulo = new HashMap<>();
        em.createQuery(DE_ARTICULOS, ValorAtributoFila.class).setParameter("productoId", productoId).getResultList()
                .forEach(v -> porArticulo.computeIfAbsent(v.getArticuloId(), k -> new java.util.ArrayList<>())
                        .add(mapeador.aDominio(v)));
        return porArticulo;
    }

    private void fijar(UUID negocioId, UUID duenoId, boolean esDeProducto, List<ValorDeAtributo> valores, Instant ahora,
            String consultaDeExistentes) {
        if (valores.isEmpty()) {
            return;
        }
        Map<UUID, ValorAtributoFila> existentes = new HashMap<>();
        em.createQuery(consultaDeExistentes, ValorAtributoFila.class)
                .setParameter("duenoId", duenoId)
                .setParameter("atributoIds", valores.stream().map(ValorDeAtributo::atributoId).toList())
                .getResultList().forEach(f -> existentes.put(f.getAtributoId(), f));
        Instant micros = ahora.truncatedTo(ChronoUnit.MICROS);
        for (ValorDeAtributo valor : valores) {
            ValorAtributoFila fila = existentes.get(valor.atributoId());
            if (fila == null) {
                fila = new ValorAtributoFila();
                fila.setId(valor.id());
                fila.setNegocioId(negocioId);
                fila.setProductoId(esDeProducto ? duenoId : null);
                fila.setArticuloId(esDeProducto ? null : duenoId);
                fila.setAtributoId(valor.atributoId());
                fila.setCreadoEn(micros);
                fila.setValor(valor.valor());
                fila.setActualizadoEn(micros);
                em.persist(fila);
            } else {
                fila.setValor(valor.valor());
                fila.setActualizadoEn(micros);
            }
        }
        em.flush();
    }
}
