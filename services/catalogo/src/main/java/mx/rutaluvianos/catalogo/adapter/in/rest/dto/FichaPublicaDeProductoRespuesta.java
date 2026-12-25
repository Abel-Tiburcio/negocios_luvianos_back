package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;

import mx.rutaluvianos.catalogo.application.dto.FichaPublicaDeProducto;

/**
 * La ficha pública de un producto (docs/84 §5.1). Los records no tienen campo de costo, de stock exacto ni de SKU: ninguna ruta
 * puede devolverlos por descuido. Las fotos traen sus tres rutas relativas y nunca un original.
 */
public record FichaPublicaDeProductoRespuesta(UUID id, UUID negocioId, UUID categoriaId, String nombre, String descripcion,
        List<ArticuloPublico> articulos, List<ImagenPublica> imagenes) {

    /** Un artículo a la venta: nombre, precio y si hay unidades disponibles (no cuántas). */
    public record ArticuloPublico(UUID id, String nombre, BigDecimal precio, String moneda, String unidadVenta,
            boolean disponible) {
    }

    /** Una foto: su lugar, si es la principal y las rutas de sus tres tamaños. */
    public record ImagenPublica(int orden, boolean principal, @JsonProperty("ruta_200") String ruta200,
            @JsonProperty("ruta_600") String ruta600, @JsonProperty("ruta_1200") String ruta1200) {
    }

    public static FichaPublicaDeProductoRespuesta de(FichaPublicaDeProducto f) {
        var p = f.producto();
        return new FichaPublicaDeProductoRespuesta(p.id(), p.negocioId(), p.categoriaId(), p.nombre(), p.descripcion(),
                f.articulos().stream().map(a -> new ArticuloPublico(a.id(), a.nombre(), a.precio().importe(), a.moneda(),
                        a.unidadVenta(), a.stock() - a.stockReservado() > 0)).toList(),
                f.imagenes().stream().map(i -> new ImagenPublica(i.orden(), i.principal(), i.ruta200(), i.ruta600(),
                        i.ruta1200())).toList());
    }
}
