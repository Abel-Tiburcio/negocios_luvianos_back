package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.text.Normalizer;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.valor.SkuDeArticulo;

/** H6: la clave del SKU pliega igual en la aplicación y en la base (que solo compara la clave ya calculada). */
class SkuDeArticuloTest {

    @Test
    void cafe_nfc_y_nfd_tienen_la_misma_clave_y_se_guardan_en_nfc() {
        String compuesto = "caf\u00e9-1";
        String descompuesto = "cafe\u0301-1";
        assertThat(SkuDeArticulo.de(descompuesto, 64)).isEqualTo(compuesto);
        assertThat(SkuDeArticulo.clave(compuesto)).isEqualTo(SkuDeArticulo.clave(descompuesto)).isEqualTo(compuesto);
        assertThat(Normalizer.isNormalized(SkuDeArticulo.clave("CAFÉ-1"), Normalizer.Form.NFKC)).isTrue();
    }

    @Test
    void la_i_con_punto_y_la_i_con_punto_combinado_tienen_la_misma_clave_aunque_la_configuracion_regional_sea_turca() {
        java.util.Locale anterior = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"));
            assertThat(SkuDeArticulo.clave("\u0130-1")).isEqualTo(SkuDeArticulo.clave("i\u0307-1"));
            assertThat(SkuDeArticulo.clave("I-1")).isEqualTo("i-1");
        } finally {
            java.util.Locale.setDefault(anterior);
        }
    }

    @Test
    void mayusculas_y_minusculas_son_el_mismo_sku_y_letras_distintas_no() {
        assertThat(SkuDeArticulo.clave("ABC-1")).isEqualTo(SkuDeArticulo.clave("abc-1"));
        assertThat(SkuDeArticulo.clave("abc-1")).isNotEqualTo(SkuDeArticulo.clave("abc-2")).isNotEqualTo(SkuDeArticulo.clave("abd-1"));
    }

    @Test
    void se_rechazan_ancho_completo_ligaduras_emoji_controles_y_simbolos() {
        for (String malo : new String[] {"\uFF21\uFF22\uFF23-1", "\uFB01-1", "SKU-\uD83D\uDE00", "SKU\u200B1", "SKU\u00A01", "SKU;1",
                "SKU<1>", "SKU\n1", "", "   ", "\u2460"}) {
            assertThatThrownBy(() -> SkuDeArticulo.de(malo, 64)).as(malo).isInstanceOf(ErrorDominio.class);
        }
        assertThat(SkuDeArticulo.de("  \u00d1and\u00fa 12.5/B_c-#3 ", 64)).isEqualTo("\u00d1and\u00fa 12.5/B_c-#3");
    }

    @Test
    void el_largo_se_cuenta_en_caracteres_y_no_en_unidades_utf16() {
        assertThat(SkuDeArticulo.de("a".repeat(64), 64)).hasSize(64);
        assertThatThrownBy(() -> SkuDeArticulo.de("a".repeat(65), 64)).isInstanceOf(ErrorDominio.class);
    }
}
