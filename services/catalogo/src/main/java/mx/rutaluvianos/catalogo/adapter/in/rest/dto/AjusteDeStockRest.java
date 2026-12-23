package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;

/** Cuerpo de {@code PUT /v1/negocios/{id}/articulos/{aid}/stock}: el stock que queda, el motivo y la versión leída. */
public record AjusteDeStockRest(BigDecimal stock, String motivo, Long version) {
}
