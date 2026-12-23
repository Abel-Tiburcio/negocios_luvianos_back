package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Cuerpo de {@code PUT /v1/negocios/{id}/productos/{pid}}: lo que no viene no cambia. El estado no se cambia por aquí. */
public record CambiosDeProductoRest(String nombre, String descripcion, UUID categoriaId, BigDecimal pesoKg,
        BigDecimal altoCm, BigDecimal anchoCm, BigDecimal largoCm, Boolean esFragil, Boolean requiereRefrigeracion,
        List<ValorDeAtributoRest> atributos, Long version) {
}
