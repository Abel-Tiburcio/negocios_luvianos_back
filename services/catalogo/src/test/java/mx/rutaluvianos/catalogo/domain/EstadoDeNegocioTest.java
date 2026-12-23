package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;

/** La tabla completa de pasos del ciclo de vida (docs/84 §4.1; docs/87 N10, N11, N14 a N18). */
class EstadoDeNegocioTest {

    @Test
    void los_unicos_pasos_permitidos_son_los_documentados() {
        Set<String> permitidos = Set.of("BORRADOR>EN_REVISION", "EN_REVISION>ACTIVO", "EN_REVISION>BORRADOR",
                "ACTIVO>SUSPENDIDO", "ACTIVO>EN_REVISION", "SUSPENDIDO>ACTIVO");
        for (EstadoDeNegocio desde : EstadoDeNegocio.values()) {
            for (EstadoDeNegocio hacia : EstadoDeNegocio.values()) {
                assertThat(desde.puedePasarA(hacia)).as("%s>%s", desde, hacia)
                        .isEqualTo(permitidos.contains("%s>%s".formatted(desde, hacia)));
            }
        }
    }

    @Test
    void solo_activo_es_publico() {
        for (EstadoDeNegocio estado : EstadoDeNegocio.values()) {
            assertThat(estado.esPublico()).as(estado.name()).isEqualTo(estado == EstadoDeNegocio.ACTIVO);
        }
    }
}
