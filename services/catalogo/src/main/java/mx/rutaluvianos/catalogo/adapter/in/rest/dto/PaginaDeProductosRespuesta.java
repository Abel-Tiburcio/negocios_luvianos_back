package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;

import mx.rutaluvianos.catalogo.application.dto.PaginaDeProductos;
import mx.rutaluvianos.catalogo.application.dto.TarjetaDeProducto;

/**
 * La respuesta de {@code GET /v1/catalogo/productos} (docs/93 B1 y B5), en snake_case como los parámetros de la búsqueda. Los records
 * no tienen campo de costo, de stock, de SKU, de teléfono, de dueño ni de ruta original: ninguna ruta puede devolverlos por descuido.
 * {@code total} es de toda la búsqueda; {@code productos}, de la página pedida.
 */
public record PaginaDeProductosRespuesta(long total, int pagina, int tamano, List<Tarjeta> productos) {

    /** La tarjeta de un producto: lo mínimo para listarlo. */
    public record Tarjeta(UUID id, String nombre, @JsonProperty("categoria_id") UUID categoriaId,
            @JsonProperty("precio_desde") BigDecimal precioDesde, String moneda, boolean disponible, Negocio negocio, Foto foto) {
    }

    /** El negocio que lo vende (id y nombre: dos negocios pueden llamarse igual, decisión 219). */
    public record Negocio(UUID id, String nombre) {
    }

    /** La foto principal en los dos tamaños de una tarjeta; nunca el original. */
    public record Foto(@JsonProperty("ruta_200") String ruta200, @JsonProperty("ruta_600") String ruta600) {
    }

    public static PaginaDeProductosRespuesta de(PaginaDeProductos pagina) {
        return new PaginaDeProductosRespuesta(pagina.total(), pagina.pagina(), pagina.tamano(),
                pagina.productos().stream().map(PaginaDeProductosRespuesta::tarjeta).toList());
    }

    private static Tarjeta tarjeta(TarjetaDeProducto t) {
        return new Tarjeta(t.id(), t.nombre(), t.categoriaId(), t.precioDesde(), t.moneda(), t.disponible(),
                new Negocio(t.negocioId(), t.negocioNombre()),
                t.foto() == null ? null : new Foto(t.foto().ruta200(), t.foto().ruta600()));
    }
}
