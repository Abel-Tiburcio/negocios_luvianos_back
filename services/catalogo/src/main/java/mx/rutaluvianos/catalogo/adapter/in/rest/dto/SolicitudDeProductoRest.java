package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Cuerpo de {@code POST /v1/negocios/{id}/productos} (v2). El negocio sale SOLO de la ruta, nunca del cuerpo: un
 * {@code negocioId}, un {@code estado} o una versión que llegaran aquí se ignoran (el producto nace siempre en BORRADOR).
 */
public record SolicitudDeProductoRest(String nombre, String descripcion, UUID categoriaId, BigDecimal pesoKg,
        BigDecimal altoCm, BigDecimal anchoCm, BigDecimal largoCm, Boolean esFragil, Boolean requiereRefrigeracion,
        List<SolicitudDeArticuloRest> articulos, List<ValorDeAtributoRest> atributos) {
}
