package mx.rutaluvianos.catalogo.application.dto;

import java.math.BigDecimal;
import java.util.List;

/** Lo que llega para editar un artículo: lo que es {@code null} no cambia. El stock NO se cambia por aquí. */
public record CambiosDeArticulo(String sku, String nombre, BigDecimal precio, BigDecimal costo, String unidadVenta,
        List<ValorDeAtributoSolicitado> atributos) {

    /** El costo es privado: nunca sale en un texto, un log ni un mensaje de error. */
    @Override
    public String toString() {
        return "CambiosDeArticulo[sku=%s, nombre=%s, precio=%s, costo=[OCULTO], unidadVenta=%s, atributos=%s]"
                .formatted(sku, nombre, precio, unidadVenta, atributos);
    }
}
