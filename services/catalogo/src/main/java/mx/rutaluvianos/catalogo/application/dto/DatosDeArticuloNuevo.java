package mx.rutaluvianos.catalogo.application.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Lo que llega para crear un artículo, sin validar (el dominio lo valida). El stock llega como número y no como entero a
 * propósito: un {@code 5.5} es un 400 y no se redondea. {@code costo} es privado: se guarda y nunca se devuelve.
 */
public record DatosDeArticuloNuevo(String sku, String nombre, BigDecimal precio, BigDecimal costo, BigDecimal stock,
        String unidadVenta, List<ValorDeAtributoSolicitado> atributos) {

    /** El costo es privado: nunca sale en un texto, un log ni un mensaje de error. */
    @Override
    public String toString() {
        return "DatosDeArticuloNuevo[sku=%s, nombre=%s, precio=%s, costo=[OCULTO], stock=%s, unidadVenta=%s, atributos=%s]"
                .formatted(sku, nombre, precio, stock, unidadVenta, atributos);
    }
}
