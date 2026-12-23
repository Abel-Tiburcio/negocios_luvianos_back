package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.time.Instant;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;

/** Los límites del plan de un negocio; un valor nulo es «sin límite». */
public record LimitesDePlanRespuesta(UUID negocioId, Integer maxProductos, Integer maxUnidades, Integer maxFotos,
        Integer maxZonas, long version, Instant actualizadoEn) {

    public static LimitesDePlanRespuesta de(LimiteDePlan limite) {
        return new LimitesDePlanRespuesta(limite.negocioId(), limite.maxProductos(), limite.maxUnidades(), limite.maxFotos(),
                limite.maxZonas(), limite.version(), limite.actualizadoEn());
    }
}
