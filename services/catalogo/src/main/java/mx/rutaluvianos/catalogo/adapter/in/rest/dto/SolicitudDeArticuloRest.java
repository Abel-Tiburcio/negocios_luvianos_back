package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Un artículo nuevo (v2). El negocio y el producto salen de la ruta; la moneda es siempre MXN; lo reservado no se manda.
 * {@code costo} es privado: se guarda y nunca se devuelve.
 */
public record SolicitudDeArticuloRest(String sku, String nombre, BigDecimal precio, BigDecimal costo, BigDecimal stock,
        String unidadVenta, List<ValorDeAtributoRest> atributos) {

    /** El costo es privado: nunca sale en un texto, un log ni un mensaje de error. */
    @Override
    public String toString() {
        return "SolicitudDeArticuloRest[sku=%s, nombre=%s, precio=%s, costo=[OCULTO], stock=%s, unidadVenta=%s, atributos=%s]"
                .formatted(sku, nombre, precio, stock, unidadVenta, atributos);
    }
}
