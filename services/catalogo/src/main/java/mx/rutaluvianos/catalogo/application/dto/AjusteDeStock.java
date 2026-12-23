package mx.rutaluvianos.catalogo.application.dto;

import java.math.BigDecimal;

/**
 * Un ajuste de stock: el stock que queda, el motivo (obligatorio) y la versión del artículo que se leyó
 * (obligatoria: sin ella dos ajustes a la vez se pisarían).
 */
public record AjusteDeStock(BigDecimal stock, String motivo, Long version) {
}
