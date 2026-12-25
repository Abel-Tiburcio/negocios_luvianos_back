package mx.rutaluvianos.catalogo.domain.valor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.estado.OrdenDeBusqueda;

/** La consulta de búsqueda (docs/93 B8 a B14, B18): se revisa entera antes de tocar la base y todo error es de texto fijo. */
class ConsultaDeBusquedaTest {

    private static final LimitesDeBusqueda LIMITES = new LimitesDeBusqueda(80, 8, 5, 20, 50, 10_000);

    private static ConsultaDeBusqueda de(String q, String orden, String pagina, String tamano) {
        return ConsultaDeBusqueda.de(LIMITES, q, null, List.of(), null, null, null, orden, pagina, tamano);
    }

    private static void rechaza(Runnable accion, String vistoEnElError) {
        assertThatThrownBy(accion::run).isInstanceOf(SolicitudDeCatalogoInvalida.class)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain(vistoEnElError));
    }

    @Test
    void sin_nada_se_pide_la_primera_pagina_de_veinte_lo_mas_reciente_primero() {
        ConsultaDeBusqueda c = de(null, null, null, null);
        assertThat(c.palabras()).isEmpty();
        assertThat(c.orden()).isEqualTo(OrdenDeBusqueda.RECIENTE);
        assertThat(c.pagina()).isZero();
        assertThat(c.tamano()).isEqualTo(20);
        assertThat(c.desplazamiento()).isZero();
    }

    @Test
    void con_texto_el_orden_por_defecto_es_relevancia_y_las_palabras_se_separan_por_espacios() {
        ConsultaDeBusqueda c = de("  Jabón   de  barra ", null, null, null);
        assertThat(c.palabras()).containsExactly("Jabón", "de", "barra");
        assertThat(c.orden()).isEqualTo(OrdenDeBusqueda.RELEVANCIA);
    }

    @Test
    void el_texto_se_toma_en_forma_nfc_para_que_a_y_acento_suelto_sean_lo_mismo() {
        assertThat(de("jabo\u0301n", null, null, null).palabras()).containsExactly("jabón");
    }

    @Test
    void el_desplazamiento_es_pagina_por_tamano_y_el_tope_de_filas_alcanzables_se_respeta() {
        assertThat(de(null, null, "3", "7").desplazamiento()).isEqualTo(21);
        assertThat(de(null, null, "200", "50").desplazamiento()).isEqualTo(10_000);
        rechaza(() -> de(null, null, "201", "50"), "201");
        rechaza(() -> de(null, null, "999999999", "50"), "999999999");
    }

    @Test
    void los_limites_del_texto_son_de_caracteres_y_de_palabras() {
        assertThat(de("a".repeat(80), null, null, null).palabras()).hasSize(1);
        rechaza(() -> de("a".repeat(81), null, null, null), "aaaaa");
        assertThat(de("😀".repeat(80), null, null, null).palabras()).hasSize(1);
        rechaza(() -> de("😀".repeat(81), null, null, null), "😀");
        assertThat(de("a b c d e f g h", null, null, null).palabras()).hasSize(8);
        rechaza(() -> de("a b c d e f g h i", null, null, null), "a b c");
        for (String malo : new String[] {"", "   ", "a\u0000b", "a\nb", "\t"}) {
            rechaza(() -> de(malo, null, null, null), "zzz");
        }
    }

    @Test
    void el_orden_es_una_lista_cerrada_en_minusculas_y_relevancia_pide_texto() {
        for (OrdenDeBusqueda orden : OrdenDeBusqueda.values()) {
            assertThat(OrdenDeBusqueda.desdeClave(orden.clave())).contains(orden);
        }
        assertThat(de("pan", "precio_asc", null, null).orden()).isEqualTo(OrdenDeBusqueda.PRECIO_ASC);
        assertThat(de("pan", "precio_desc", null, null).orden()).isEqualTo(OrdenDeBusqueda.PRECIO_DESC);
        assertThat(de(null, "reciente", null, null).orden()).isEqualTo(OrdenDeBusqueda.RECIENTE);
        for (String malo : new String[] {"PRECIO_ASC", "Reciente", "precio", "", " reciente", "reciente ", "id; DROP TABLE x"}) {
            rechaza(() -> de("pan", malo, null, null), "DROP");
        }
        rechaza(() -> de(null, "relevancia", null, null), "zzz");
    }

    @Test
    void los_precios_son_decimales_de_hasta_nueve_enteros_y_dos_decimales_sin_notacion_cientifica() {
        ConsultaDeBusqueda c = ConsultaDeBusqueda.de(LIMITES, null, null, List.of(), "10", "20.50", null, null, null, null);
        assertThat(c.precioMin()).isEqualByComparingTo(new BigDecimal("10"));
        assertThat(c.precioMax()).isEqualByComparingTo(new BigDecimal("20.50"));
        for (String malo : new String[] {"-1", "1e3", "NaN", "1.234", "1234567890", "", " ", "1.", ".5", "+5", "1,5", "99999999999999999999"}) {
            rechaza(() -> ConsultaDeBusqueda.de(LIMITES, null, null, List.of(), malo, null, null, null, null, null), "99999999");
            rechaza(() -> ConsultaDeBusqueda.de(LIMITES, null, null, List.of(), null, malo, null, null, null, null), "99999999");
        }
        rechaza(() -> ConsultaDeBusqueda.de(LIMITES, null, null, List.of(), "20", "10", null, null, null, null), "20");
        assertThat(ConsultaDeBusqueda.de(LIMITES, null, null, List.of(), "10", "10", null, null, null, null).precioMax())
                .isEqualByComparingTo(new BigDecimal("10"));
        assertThat(ConsultaDeBusqueda.de(LIMITES, null, null, List.of(), "999999999", null, null, null, null, null).precioMin())
                .isEqualByComparingTo(new BigDecimal("999999999"));
    }

    @Test
    void tamano_y_pagina_son_enteros_en_su_rango() {
        assertThat(de(null, null, "0", "1").tamano()).isEqualTo(1);
        assertThat(de(null, null, "0", "50").tamano()).isEqualTo(50);
        for (String malo : new String[] {"0", "51", "-1", "x", "", "1.5", "1e1", "9999999999"}) {
            rechaza(() -> de(null, null, null, malo), "9999999999");
        }
        for (String malo : new String[] {"-1", "x", "", "1.5", "9999999999"}) {
            rechaza(() -> de(null, null, malo, null), "9999999999");
        }
    }

    @Test
    void los_filtros_de_atributo_son_a_lo_mas_cinco_sin_repetir_atributo_y_con_uuid_y_valor() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        ConsultaDeBusqueda c = ConsultaDeBusqueda.de(LIMITES, null, null, List.of("%s:Rojo".formatted(a), "%s:con:dos".formatted(b)), null,
                null, null, null, null, null);
        assertThat(c.atributos()).containsExactly(new FiltroDeAtributo(a, "Rojo"), new FiltroDeAtributo(b, "con:dos"));
        List<String> seis = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            seis.add("%s:v".formatted(UUID.randomUUID()));
        }
        assertThat(ConsultaDeBusqueda.de(LIMITES, null, null, seis.subList(0, 5), null, null, null, null, null, null).atributos()).hasSize(5);
        rechaza(() -> ConsultaDeBusqueda.de(LIMITES, null, null, seis, null, null, null, null, null, null), seis.getFirst());
        for (String malo : new String[] {"sin-dos-puntos", "no-uuid:valor", "%s:".formatted(a), ":x", "%s:%s".formatted(a, "x".repeat(201)),
                "%s:a\u0000b".formatted(a)}) {
            rechaza(() -> ConsultaDeBusqueda.de(LIMITES, null, null, List.of(malo), null, null, null, null, null, null), "no-uuid");
        }
        rechaza(() -> ConsultaDeBusqueda.de(LIMITES, null, null, List.of("%s:uno".formatted(a), "%s:otro".formatted(a)), null, null, null,
                null, null, null), "otro");
    }

    @Test
    void categoria_y_zona_son_uuid_estrictos() {
        UUID u = UUID.randomUUID();
        assertThat(ConsultaDeBusqueda.de(LIMITES, null, u.toString(), List.of(), null, null, u.toString(), null, null, null).categoriaId())
                .isEqualTo(u);
        for (String malo : new String[] {"", "x", "1-1-1-1-1", "' OR 1=1 --", "%s ".formatted(u), "{%s}".formatted(u)}) {
            rechaza(() -> ConsultaDeBusqueda.de(LIMITES, null, malo, List.of(), null, null, null, null, null, null), "OR 1=1");
            rechaza(() -> ConsultaDeBusqueda.de(LIMITES, null, null, List.of(), null, null, malo, null, null, null), "OR 1=1");
        }
    }

    @Test
    void los_limites_no_aceptan_valores_que_no_tienen_sentido() {
        assertThatThrownBy(() -> new LimitesDeBusqueda(0, 8, 5, 20, 50, 10_000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LimitesDeBusqueda(80, 0, 5, 20, 50, 10_000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LimitesDeBusqueda(80, 8, 0, 20, 50, 10_000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LimitesDeBusqueda(80, 8, 5, 0, 50, 10_000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LimitesDeBusqueda(80, 8, 5, 20, 0, 10_000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LimitesDeBusqueda(80, 8, 5, 20, 50, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LimitesDeBusqueda(80, 8, 5, 60, 50, 10_000)).isInstanceOf(IllegalArgumentException.class);
    }
}
