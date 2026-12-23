package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

/**
 * Cuerpo de las decisiones del admin: {@code motivo} (obligatorio al rechazar y suspender, se ignora en lo demás) y la
 * {@code version} que vio (opcional). Nada más se lee del cuerpo.
 */
public record DecisionSobreNegocioRest(String motivo, Long version) {
}
