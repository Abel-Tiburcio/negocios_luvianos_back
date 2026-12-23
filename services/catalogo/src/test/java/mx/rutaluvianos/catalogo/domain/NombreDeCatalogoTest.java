package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;

/** docs/86 K4 (nombre único sin acentos ni mayúsculas) y K11 (nombres vacíos, largos o con caracteres de control). */
class NombreDeCatalogoTest {

    @Test
    void k4_dos_nombres_que_solo_cambian_en_acentos_mayusculas_o_espacios_son_el_mismo() {
        String referencia = NombreDeCatalogo.de("Panadería y tortillería").normalizado();
        for (String otraForma : List.of("panaderia y tortilleria", "PANADERÍA Y TORTILLERÍA", "  Panaderia   y tortilleria ",
                "Panade\u0072i\u0301a y tortillería")) {
            assertThat(NombreDeCatalogo.de(otraForma).normalizado()).as(otraForma).isEqualTo(referencia);
        }
    }

    @Test
    void k4_nombres_distintos_no_chocan() {
        assertThat(NombreDeCatalogo.de("Limpieza").normalizado()).isNotEqualTo(NombreDeCatalogo.de("Limpiezas").normalizado());
        assertThat(NombreDeCatalogo.de("Hogar").normalizado()).isNotEqualTo(NombreDeCatalogo.de("Hogar 2").normalizado());
    }

    @Test
    void el_texto_que_se_muestra_conserva_acentos_y_mayusculas_pero_sin_espacios_de_sobra() {
        NombreDeCatalogo nombre = NombreDeCatalogo.de("   Electrónica    y accesorios  ");
        assertThat(nombre.texto()).isEqualTo("Electrónica y accesorios");
        assertThat(nombre.normalizado()).isEqualTo("electronica y accesorios");
    }

    @Test
    void k11_vacio_nulo_o_solo_espacios_se_rechaza() {
        for (String malo : new String[] {null, "", "   ", "\u00A0", "\u2003", "\u3000"}) {
            assertThatThrownBy(() -> NombreDeCatalogo.de(malo)).as("[%s]", malo).isInstanceOf(NombreDeCatalogoInvalido.class);
        }
    }

    @Test
    void k11_cien_caracteres_si_ciento_uno_no() {
        assertThat(NombreDeCatalogo.de("a".repeat(100)).texto()).hasSize(100);
        assertThat(NombreDeCatalogo.de("é".repeat(100)).texto()).hasSize(100);
        assertThatThrownBy(() -> NombreDeCatalogo.de("a".repeat(101))).isInstanceOf(NombreDeCatalogoInvalido.class);
        // 100 emojis ocupan 200 unidades de UTF-16 pero son 100 caracteres: caben; 101 no.
        assertThat(NombreDeCatalogo.de("😀".repeat(100)).texto().codePointCount(0, 200)).isEqualTo(100);
        assertThatThrownBy(() -> NombreDeCatalogo.de("😀".repeat(101))).isInstanceOf(NombreDeCatalogoInvalido.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\u0000b", "\u0000", "a\u0007b", "a\tb", "a\nb", "a\rb", "a\u007Fb", "a\u0085b",
            "a\u200Bb", "a\u202Eb", "a\uFEFFb", "a\u2028b", "a\u2029b", "a\uD800b", "a\uDC00", "a\uE000b", "a\u0378b"})
    void k11_caracteres_de_control_formato_invisibles_o_invalidos_se_rechazan(String malo) {
        assertThatThrownBy(() -> NombreDeCatalogo.de(malo)).isInstanceOf(NombreDeCatalogoInvalido.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u2800", "a\u2800b", "\u115F", "a\u1160b", "\u3164", "Pan\u3164", "\uFFA0", "\uFFA0Pan",
            "a\u00A0b", "a\u2003b", "a\u3000b", "a\u202Fb", "a\u1680b", "a\u034Fb", "a\uFE0Fb", "a\uDB40\uDD00b",
            "a\u17B4b", "a\u180Bb", "a\uFFFCb", "a\u00ADb", "a\u2060b", "a\uDB40\uDC41b"})
    void h06_los_invisibles_los_espacios_raros_y_los_rellenos_se_rechazan(String malo) {
        assertThatThrownBy(() -> NombreDeCatalogo.de(malo)).as("[%s]", malo).isInstanceOf(NombreDeCatalogoInvalido.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"P\u0430n", "Pan\u0430dería", "\u03B1lpha", "Caf\u0435", "H\u043Egar y limpieza", "Bebidas s\u0456n alcohol"})
    void h06_una_palabra_con_latin_y_cirilico_o_griego_se_rechaza(String malo) {
        assertThatThrownBy(() -> NombreDeCatalogo.de(malo)).as("[%s]", malo).isInstanceOf(NombreDeCatalogoInvalido.class);
    }

    @Test
    void h06_un_alfabeto_completo_no_latino_y_las_palabras_separadas_si_se_aceptan() {
        assertThat(NombreDeCatalogo.de("Хлеб").texto()).isEqualTo("Хлеб");
        assertThat(NombreDeCatalogo.de("Αλφα").texto()).isEqualTo("Αλφα");
        assertThat(NombreDeCatalogo.de("Pan Хлеб").texto()).isEqualTo("Pan Хлеб");
        assertThat(NombreDeCatalogo.de("Niño y año 2").texto()).isEqualTo("Niño y año 2");
    }

    @Test
    void h06_el_plegado_junta_ancho_completo_ligaduras_y_formas_de_compatibilidad() {
        assertThat(NombreDeCatalogo.de("ＰＡＮ").normalizado()).isEqualTo("pan");
        assertThat(NombreDeCatalogo.de("ﬁesta").normalizado()).isEqualTo("fiesta");
        assertThat(NombreDeCatalogo.de("ﬃ").normalizado()).isEqualTo("ffi");
        assertThat(NombreDeCatalogo.de("Ｈｏｇａｒ №1").normalizado()).isEqualTo("hogar no1");
        assertThat(NombreDeCatalogo.de("ＰＡＮ").normalizado()).isEqualTo(NombreDeCatalogo.de("pan").normalizado());
        assertThat(NombreDeCatalogo.de("Ⅻ").normalizado()).isEqualTo("xii");
    }

    @Test
    void k11_un_nombre_que_solo_tiene_marcas_combinantes_se_rechaza() {
        assertThatThrownBy(() -> NombreDeCatalogo.de("\u0301\u0302")).isInstanceOf(NombreDeCatalogoInvalido.class);
    }

    @Test
    void k11_el_mensaje_no_repite_lo_que_mando_quien_llama() {
        assertThatThrownBy(() -> NombreDeCatalogo.de("<script>\u0000secreto"))
                .hasMessageNotContaining("script").hasMessageNotContaining("secreto");
        assertThatThrownBy(() -> NombreDeCatalogo.de("x".repeat(500))).hasMessageNotContaining("xxxx");
    }
}
