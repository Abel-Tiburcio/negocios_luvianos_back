package mx.rutaluvianos.catalogo.application.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Lo que llega para crear un producto en {@code BORRADOR} (sin validar). Puede venir incompleto (sin peso, medidas ni
 * categoría) y con 0 o más artículos: lo que falta se pide al publicar. El estado, el negocio y las fechas nunca vienen
 * de aquí.
 */
public record DatosDeProductoNuevo(String nombre, String descripcion, UUID categoriaId, BigDecimal pesoKg,
        BigDecimal altoCm, BigDecimal anchoCm, BigDecimal largoCm, Boolean esFragil, Boolean requiereRefrigeracion,
        List<DatosDeArticuloNuevo> articulos, List<ValorDeAtributoSolicitado> atributos) {
}
