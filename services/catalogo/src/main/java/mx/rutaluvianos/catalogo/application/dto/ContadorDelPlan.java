package mx.rutaluvianos.catalogo.application.dto;

/**
 * El contador «12 de 40» del negocio (docs/84 §5.2): cuántos productos y cuántas unidades en stock tiene y cuánto deja su
 * plan. Un límite {@code null} es «sin límite»; con {@code planConfigurado} en falso el admin todavía no cargó el plan.
 */
public record ContadorDelPlan(long productos, long unidades, Integer maxProductos, Integer maxUnidades,
        boolean planConfigurado) {
}
