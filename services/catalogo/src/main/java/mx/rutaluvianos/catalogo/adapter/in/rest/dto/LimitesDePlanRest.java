package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;

/**
 * Cuerpo de {@code PUT /v1/admin/negocios/{id}/limites-de-plan}: reemplazo COMPLETO. Los cuatro límites tienen que venir
 * escritos; un {@code null} escrito a propósito significa «sin límite», pero un campo AUSENTE es 400 (un cuerpo vacío no puede
 * quitarle los límites a un negocio). Por eso se lee como mapa: un record no distingue «ausente» de {@code null}.
 */
public record LimitesDePlanRest(BigDecimal maxProductos, BigDecimal maxUnidades, BigDecimal maxFotos, BigDecimal maxZonas,
        Long version) {

    private static final List<String> CAMPOS = List.of("maxProductos", "maxUnidades", "maxFotos", "maxZonas");

    public static LimitesDePlanRest de(Map<String, BigDecimal> cuerpo) {
        if (cuerpo == null) {
            throw new SolicitudDeCatalogoInvalida("Falta el cuerpo con los cuatro límites");
        }
        for (String campo : CAMPOS) {
            if (!cuerpo.containsKey(campo)) {
                throw new SolicitudDeCatalogoInvalida(
                        "Falta «%s» (mándalo en null si ese límite no existe)".formatted(campo));
            }
        }
        Long version = null;
        BigDecimal pedida = cuerpo.get("version");
        if (pedida != null) {
            try {
                version = pedida.longValueExact();
            } catch (ArithmeticException e) {
                throw new SolicitudDeCatalogoInvalida("La versión debe ser un número entero");
            }
        }
        return new LimitesDePlanRest(cuerpo.get("maxProductos"), cuerpo.get("maxUnidades"), cuerpo.get("maxFotos"),
                cuerpo.get("maxZonas"), version);
    }
}
