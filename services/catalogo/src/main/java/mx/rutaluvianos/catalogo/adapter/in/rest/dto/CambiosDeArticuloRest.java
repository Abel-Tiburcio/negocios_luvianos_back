package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;
import java.util.List;

/** Cuerpo de {@code PUT /v1/negocios/{id}/articulos/{aid}}: lo que no viene no cambia. El stock tiene su propia ruta. */
public record CambiosDeArticuloRest(String sku, String nombre, BigDecimal precio, BigDecimal costo, String unidadVenta,
        List<ValorDeAtributoRest> atributos, Long version) {

    /** El costo es privado: nunca sale en un texto, un log ni un mensaje de error. */
    @Override
    public String toString() {
        return "CambiosDeArticuloRest[sku=%s, nombre=%s, precio=%s, costo=[OCULTO], unidadVenta=%s, atributos=%s, version=%s]"
                .formatted(sku, nombre, precio, unidadVenta, atributos, version);
    }
}
