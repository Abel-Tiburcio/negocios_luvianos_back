package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import mx.rutaluvianos.catalogo.application.dto.ArticuloInterno;

/** El artículo para un servicio (snake_case). <strong>Sin costo</strong>: el record no tiene ese campo. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record ArticuloInternoRespuesta(UUID id, UUID negocioId, UUID productoId, String nombre, BigDecimal precio,
        String moneda, String unidadVenta, String estado, String estadoDelProducto, String estadoDelNegocio, int disponible) {

    public static ArticuloInternoRespuesta de(ArticuloInterno articulo) {
        return new ArticuloInternoRespuesta(articulo.id(), articulo.negocioId(), articulo.productoId(), articulo.nombre(),
                articulo.precio(), articulo.moneda(), articulo.unidadVenta(), articulo.estado(), articulo.estadoDelProducto(),
                articulo.estadoDelNegocio(), articulo.disponible());
    }
}
