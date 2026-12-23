package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.Articulo;
import mx.rutaluvianos.catalogo.domain.modelo.ValorDeAtributo;

/**
 * Un artículo en la API v2. <strong>Nunca lleva el costo</strong> (es privado del dueño): el record no tiene ese campo, así que
 * ninguna ruta puede devolverlo por descuido. {@code atributos} va nulo en el listado.
 */
public record ArticuloRespuesta(UUID id, UUID productoId, String sku, String nombre, BigDecimal precio, String moneda,
        int stock, int stockReservado, String unidadVenta, long version, Instant creadoEn, Instant actualizadoEn,
        List<ValorDeAtributoRest> atributos) {

    public static ArticuloRespuesta de(Articulo articulo, List<ValorDeAtributo> valores) {
        return new ArticuloRespuesta(articulo.id(), articulo.productoId(), articulo.sku(), articulo.nombre(),
                articulo.precio().importe(), articulo.moneda(), articulo.stock(), articulo.stockReservado(),
                articulo.unidadVenta(), articulo.version(), articulo.creadoEn(), articulo.actualizadoEn(),
                valores == null ? null : valores.stream().map(v -> new ValorDeAtributoRest(v.atributoId(), v.valor())).toList());
    }
}
