package mx.rutaluvianos.catalogo.application.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Lo que llega para editar un producto: lo que es {@code null} no cambia. El estado no se cambia por aquí. */
public record CambiosDeProducto(String nombre, String descripcion, UUID categoriaId, BigDecimal pesoKg, BigDecimal altoCm,
        BigDecimal anchoCm, BigDecimal largoCm, Boolean esFragil, Boolean requiereRefrigeracion,
        List<ValorDeAtributoSolicitado> atributos) {
}
