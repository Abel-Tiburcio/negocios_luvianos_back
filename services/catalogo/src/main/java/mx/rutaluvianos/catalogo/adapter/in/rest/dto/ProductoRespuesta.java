package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ProductoConArticulos;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;

/**
 * Un producto en la API v2 con sus artículos. Nunca lleva costo ni datos de otros negocios. {@code atributos} va nulo en el
 * listado (solo el detalle los trae).
 */
public record ProductoRespuesta(UUID id, UUID negocioId, UUID categoriaId, String nombre, String descripcion,
        BigDecimal pesoKg, BigDecimal altoCm, BigDecimal anchoCm, BigDecimal largoCm, boolean esFragil,
        boolean requiereRefrigeracion, String estado, long version, Instant creadoEn, Instant actualizadoEn,
        List<ArticuloRespuesta> articulos, List<ValorDeAtributoRest> atributos) {

    public static ProductoRespuesta de(ProductoConArticulos completo, boolean conAtributos) {
        Producto p = completo.producto();
        return new ProductoRespuesta(p.id(), p.negocioId(), p.categoriaId(), p.nombre(), p.descripcion(), p.pesoKg(),
                p.altoCm(), p.anchoCm(), p.largoCm(), p.esFragil(), p.requiereRefrigeracion(), p.estado().name(),
                p.version(), p.creadoEn(), p.actualizadoEn(),
                completo.articulos().stream()
                        .map(a -> ArticuloRespuesta.de(a, conAtributos ? completo.valoresPorArticulo().getOrDefault(a.id(), List.of()) : null))
                        .toList(),
                conAtributos ? completo.valoresDelProducto().stream()
                        .map(v -> new ValorDeAtributoRest(v.atributoId(), v.valor())).toList() : null);
    }
}
