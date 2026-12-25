package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.error.FormatoDeImagenNoSoportado;
import mx.rutaluvianos.catalogo.domain.error.ImagenDemasiadoGrande;
import mx.rutaluvianos.catalogo.domain.error.ImagenInvalida;
import mx.rutaluvianos.catalogo.domain.error.LimiteDePlanExcedido;
import mx.rutaluvianos.catalogo.domain.error.PlanNoConfigurado;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.estado.TamanoDeImagen;
import mx.rutaluvianos.catalogo.domain.modelo.ImagenProducto;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeImagenes;
import mx.rutaluvianos.catalogo.domain.valor.FormatoDeImagen;
import mx.rutaluvianos.catalogo.domain.valor.RutaDeImagen;
import mx.rutaluvianos.catalogo.soporte.ImagenesDePrueba;

/** Las reglas puras de las fotos (docs/90 F1, F2, F4 a F10, F15): formato por firma, medidas, plan, tope y rutas. */
class ImagenesDeProductoTest {

    private static final Instant AHORA = Instant.parse("2026-12-24T10:00:00Z");

    private static LimiteDePlan plan(Integer maxFotos) {
        return new LimiteDePlan(UUID.randomUUID(), null, null, maxFotos, null, 0, AHORA, AHORA);
    }

    private static ImagenProducto foto(int orden) {
        return ImagenProducto.nueva(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), orden, orden == 1, 10, 20, 30, AHORA);
    }

    @Test
    void el_formato_se_decide_por_la_firma_de_los_bytes() {
        assertThat(FormatoDeImagen.detectar(ImagenesDePrueba.jpg(20, 20))).isEqualTo(FormatoDeImagen.JPEG);
        assertThat(FormatoDeImagen.detectar(ImagenesDePrueba.png(20, 20))).isEqualTo(FormatoDeImagen.PNG);
        assertThat(FormatoDeImagen.detectar(ImagenesDePrueba.webp(20, 20))).isEqualTo(FormatoDeImagen.WEBP);
    }

    @Test
    void lo_que_no_es_jpg_png_ni_webp_es_415_y_heic_tiene_su_mensaje() {
        for (byte[] otro : List.of(ImagenesDePrueba.ejecutable(), ImagenesDePrueba.html(), ImagenesDePrueba.svg(), ImagenesDePrueba.pdf(),
                new byte[] {1}, new byte[] {(byte) 0xFF, (byte) 0xD8})) {
            assertThatThrownBy(() -> FormatoDeImagen.detectar(otro)).isInstanceOf(FormatoDeImagenNoSoportado.class);
        }
        assertThatThrownBy(() -> FormatoDeImagen.detectar(ImagenesDePrueba.heic())).isInstanceOf(FormatoDeImagenNoSoportado.class)
                .hasMessageContaining("HEIC");
        assertThatThrownBy(() -> FormatoDeImagen.detectar(new byte[0])).isInstanceOf(ImagenInvalida.class);
        // RIFF sin WEBP y una caja ftyp de otra marca (un MP4) no son fotos.
        byte[] wav = "RIFF....WAVEfmt ".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> FormatoDeImagen.detectar(wav)).isInstanceOf(FormatoDeImagenNoSoportado.class);
        byte[] mp4 = ImagenesDePrueba.heic();
        System.arraycopy("isom".getBytes(java.nio.charset.StandardCharsets.US_ASCII), 0, mp4, 8, 4);
        assertThatThrownBy(() -> FormatoDeImagen.detectar(mp4)).isInstanceOf(FormatoDeImagenNoSoportado.class)
                .hasMessageNotContaining("HEIC");
    }

    @Test
    void el_peso_de_entrada_se_compara_con_el_maximo() {
        PoliticaDeImagenes.exigirPesoDeEntrada(5L * 1024 * 1024, 5L * 1024 * 1024);
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirPesoDeEntrada(5L * 1024 * 1024 + 1, 5L * 1024 * 1024))
                .isInstanceOf(ImagenDemasiadoGrande.class);
    }

    @Test
    void las_medidas_se_comparan_con_lado_y_megapixeles_con_sus_fronteras() {
        PoliticaDeImagenes.exigirMedidas(8_000, 5_000, 8_000, 40_000_000L);
        PoliticaDeImagenes.exigirMedidas(1, 1, 8_000, 40_000_000L);
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirMedidas(8_001, 10, 8_000, 40_000_000L)).isInstanceOf(ImagenDemasiadoGrande.class);
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirMedidas(10, 8_001, 8_000, 40_000_000L)).isInstanceOf(ImagenDemasiadoGrande.class);
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirMedidas(8_000, 5_001, 8_000, 40_000_000L)).isInstanceOf(ImagenDemasiadoGrande.class);
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirMedidas(0, 10, 8_000, 40_000_000L)).isInstanceOf(ImagenInvalida.class);
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirMedidas(10, -1, 8_000, 40_000_000L)).isInstanceOf(ImagenInvalida.class);
        // Sin desbordar: dos lados enormes no dan un producto negativo que se cuele.
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirMedidas(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, 40_000_000L))
                .isInstanceOf(ImagenDemasiadoGrande.class);
    }

    @Test
    void cabe_otra_foto_segun_el_plan_y_nunca_pasa_de_cinco() {
        PoliticaDeImagenes.exigirQueCabeOtra(plan(1), 0);
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirQueCabeOtra(plan(1), 1)).isInstanceOf(LimiteDePlanExcedido.class)
                .hasMessageContaining("1");
        PoliticaDeImagenes.exigirQueCabeOtra(plan(3), 2);
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirQueCabeOtra(plan(3), 3)).isInstanceOf(LimiteDePlanExcedido.class);
        PoliticaDeImagenes.exigirQueCabeOtra(plan(null), 4);
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirQueCabeOtra(plan(null), 5)).isInstanceOf(LimiteDePlanExcedido.class)
                .hasMessageContaining("5");
        PoliticaDeImagenes.exigirQueCabeOtra(plan(99), 4);
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirQueCabeOtra(plan(99), 5)).isInstanceOf(LimiteDePlanExcedido.class);
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirQueCabeOtra(plan(0), 0)).isInstanceOf(LimiteDePlanExcedido.class);
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirQueCabeOtra(null, 0)).isInstanceOf(PlanNoConfigurado.class);
        assertThat(PoliticaDeImagenes.TOPE_POR_PRODUCTO).isEqualTo(5);
    }

    @Test
    void reordenar_exige_exactamente_las_fotos_del_producto_cada_una_una_vez() {
        List<ImagenProducto> actuales = List.of(foto(1), foto(2), foto(3));
        List<UUID> ids = actuales.stream().map(ImagenProducto::id).toList();
        List<UUID> invertida = List.of(ids.get(2), ids.get(1), ids.getFirst());
        assertThat(PoliticaDeImagenes.exigirOrdenCompleto(actuales, invertida)).containsExactlyElementsOf(invertida);
        for (List<UUID> mala : List.of(ids.subList(0, 2), List.of(ids.getFirst(), ids.getFirst(), ids.get(1)),
                List.of(ids.getFirst(), ids.get(1), UUID.randomUUID()), List.<UUID>of(), java.util.Arrays.asList(ids.getFirst(), null, ids.get(2)))) {
            assertThatThrownBy(() -> PoliticaDeImagenes.exigirOrdenCompleto(actuales, mala)).isInstanceOf(SolicitudDeCatalogoInvalida.class);
        }
        assertThatThrownBy(() -> PoliticaDeImagenes.exigirOrdenCompleto(actuales, null)).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    @Test
    void las_rutas_las_arma_el_servidor_y_solo_esa_forma_es_valida() {
        UUID negocio = UUID.randomUUID();
        UUID foto = UUID.randomUUID();
        for (TamanoDeImagen tamano : TamanoDeImagen.values()) {
            String ruta = RutaDeImagen.de(negocio, foto, tamano);
            assertThat(ruta).isEqualTo("%s/%s_%d.webp".formatted(negocio, foto, tamano.ladoMayor()));
            assertThat(RutaDeImagen.esValida(ruta)).isTrue();
            assertThat(RutaDeImagen.negocioDe(ruta)).isEqualTo(negocio);
        }
        assertThat(TamanoDeImagen.values()).extracting(TamanoDeImagen::ladoMayor).containsExactly(200, 600, 1200);
        String ok = RutaDeImagen.de(negocio, foto, TamanoDeImagen.LADO_200);
        for (String mala : new String[] {null, "", "../etc/passwd", "/%s".formatted(ok), "%s/../%s".formatted(negocio, ok), ok.toUpperCase(),
                ok.replace("_200", "_300"), ok.replace(".webp", ".png"), "%s ".formatted(ok), " %s".formatted(ok), "%s\n".formatted(ok),
                ok.replace('/', '\\'), "%s/%s_200.webp".formatted(negocio, "x"), "%s%%00".formatted(ok), "a/%s".formatted(ok)}) {
            assertThat(RutaDeImagen.esValida(mala)).as(String.valueOf(mala)).isFalse();
        }
    }

    @Test
    void una_foto_no_acepta_rutas_ajenas_ni_pesos_cero_ni_orden_cero() {
        ImagenProducto f = foto(2);
        assertThat(f.rutas()).hasSize(3);
        assertThat(f.bytesTotales()).isEqualTo(60);
        assertThat(f.en(1, true, AHORA).orden()).isEqualTo(1);
        assertThatThrownBy(() -> new ImagenProducto(f.id(), f.negocioId(), f.productoId(), 1, true, "../x", f.ruta600(), f.ruta1200(), 1, 1, 1, 0,
                AHORA, AHORA)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ImagenProducto.nueva(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 1, true, 0, 1, 1, AHORA))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ImagenProducto.nueva(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 0, true, 1, 1, 1, AHORA))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
