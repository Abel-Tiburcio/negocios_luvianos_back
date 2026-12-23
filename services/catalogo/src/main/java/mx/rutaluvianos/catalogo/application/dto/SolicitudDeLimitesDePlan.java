package mx.rutaluvianos.catalogo.application.dto;

import java.math.BigDecimal;

/** Los límites del plan tal como llegaron (sin validar): {@code null} es «sin límite». Es un reemplazo completo. */
public record SolicitudDeLimitesDePlan(BigDecimal maxProductos, BigDecimal maxUnidades, BigDecimal maxFotos,
        BigDecimal maxZonas) {
}
