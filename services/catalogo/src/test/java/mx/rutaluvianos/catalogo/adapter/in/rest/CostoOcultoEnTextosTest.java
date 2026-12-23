package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.CambiosDeArticuloRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.SolicitudDeArticuloRest;
import mx.rutaluvianos.catalogo.application.dto.CambiosDeArticulo;
import mx.rutaluvianos.catalogo.application.dto.DatosDeArticuloNuevo;

/** N7: el costo es privado también en el texto de los objetos que lo reciben (un log o un mensaje de error no lo filtran). */
class CostoOcultoEnTextosTest {

    private static final BigDecimal COSTO = new BigDecimal("4567.89");

    @Test
    void ningun_objeto_que_recibe_el_costo_lo_muestra_en_su_texto() {
        List<String> textos = List.of(
                new DatosDeArticuloNuevo("SKU-1", "Bolsa", new BigDecimal("9.50"), COSTO, new BigDecimal("3"), "pieza", List.of()).toString(),
                new CambiosDeArticulo("SKU-1", "Bolsa", new BigDecimal("9.50"), COSTO, "pieza", null).toString(),
                new SolicitudDeArticuloRest("SKU-1", "Bolsa", new BigDecimal("9.50"), COSTO, new BigDecimal("3"), "pieza", List.of()).toString(),
                new CambiosDeArticuloRest("SKU-1", "Bolsa", new BigDecimal("9.50"), COSTO, "pieza", null, 2L).toString());
        for (String texto : textos) {
            assertThat(texto).doesNotContain("4567").contains("[OCULTO]").contains("SKU-1").contains("9.50");
        }
    }
}
