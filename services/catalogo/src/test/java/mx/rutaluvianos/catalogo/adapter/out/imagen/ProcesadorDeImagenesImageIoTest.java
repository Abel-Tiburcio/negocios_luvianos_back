package mx.rutaluvianos.catalogo.adapter.out.imagen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.application.dto.ImagenRecompuesta;
import mx.rutaluvianos.catalogo.application.soporte.ProcesadorSaturado;
import mx.rutaluvianos.catalogo.domain.error.FormatoDeImagenNoSoportado;
import mx.rutaluvianos.catalogo.domain.error.ImagenDemasiadoGrande;
import mx.rutaluvianos.catalogo.domain.error.ImagenInvalida;
import mx.rutaluvianos.catalogo.domain.estado.TamanoDeImagen;
import mx.rutaluvianos.catalogo.soporte.ImagenesDePrueba;

/** El procesador (docs/90 F1, F3, F7 a F10, F16): tamaños, EXIF, límites antes de decodificar y tope de concurrencia. */
class ProcesadorDeImagenesImageIoTest {

    private static ProcesadorDeImagenesImageIo procesador() {
        return new ProcesadorDeImagenesImageIo(8_000, 40_000_000L, 80, 2, Duration.ofSeconds(30));
    }

    private static BufferedImage leer(byte[] webp) throws Exception {
        return ImageIO.read(new ByteArrayInputStream(webp));
    }

    @Test
    void produce_tres_webp_de_200_600_y_1200_de_lado_mayor_conservando_la_proporcion() throws Exception {
        ImagenRecompuesta r = procesador().recomponer(ImagenesDePrueba.jpg(3000, 1500));
        assertThat(r.de(TamanoDeImagen.LADO_200).length).isPositive();
        assertThat(leer(r.de(TamanoDeImagen.LADO_200)).getWidth()).isEqualTo(200);
        assertThat(leer(r.de(TamanoDeImagen.LADO_200)).getHeight()).isEqualTo(100);
        assertThat(leer(r.de(TamanoDeImagen.LADO_600)).getWidth()).isEqualTo(600);
        assertThat(leer(r.de(TamanoDeImagen.LADO_1200)).getWidth()).isEqualTo(1200);
        assertThat(leer(r.de(TamanoDeImagen.LADO_1200)).getHeight()).isEqualTo(600);
    }

    @Test
    void nunca_agranda_y_una_imagen_de_un_pixel_funciona() throws Exception {
        ImagenRecompuesta chica = procesador().recomponer(ImagenesDePrueba.png(150, 80));
        for (TamanoDeImagen t : TamanoDeImagen.values()) {
            assertThat(leer(chica.de(t)).getWidth()).as(t.name()).isEqualTo(150);
            assertThat(leer(chica.de(t)).getHeight()).isEqualTo(80);
        }
        ImagenRecompuesta unPixel = procesador().recomponer(ImagenesDePrueba.png(1, 1));
        assertThat(leer(unPixel.de(TamanoDeImagen.LADO_1200)).getWidth()).isEqualTo(1);
        // Una tira de 8,000 x 1: el lado mayor se reduce y el menor no se va a cero.
        ImagenRecompuesta tira = procesador().recomponer(ImagenesDePrueba.png(8_000, 1));
        assertThat(leer(tira.de(TamanoDeImagen.LADO_200)).getWidth()).isEqualTo(200);
        assertThat(leer(tira.de(TamanoDeImagen.LADO_200)).getHeight()).isEqualTo(1);
    }

    @Test
    void lee_webp_y_conserva_la_transparencia_de_un_png() throws Exception {
        assertThat(leer(procesador().recomponer(ImagenesDePrueba.webp(500, 300)).de(TamanoDeImagen.LADO_600)).getWidth()).isEqualTo(500);
        BufferedImage transparente = new BufferedImage(300, 300, BufferedImage.TYPE_INT_ARGB);
        for (int x = 150; x < 300; x++) {
            for (int y = 0; y < 300; y++) {
                transparente.setRGB(x, y, 0xFFFF0000);
            }
        }
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
        ImageIO.write(transparente, "png", png);
        BufferedImage salida = leer(procesador().recomponer(png.toByteArray()).de(TamanoDeImagen.LADO_600));
        assertThat(new java.awt.Color(salida.getRGB(10, 150), true).getAlpha()).as("la mitad transparente sigue transparente").isLessThan(30);
        assertThat(new java.awt.Color(salida.getRGB(290, 150), true).getAlpha()).isGreaterThan(225);
    }

    @Test
    void las_ocho_orientaciones_del_exif_dejan_la_foto_derecha() throws Exception {
        for (int orientacion = 1; orientacion <= 8; orientacion++) {
            BufferedImage r = leer(procesador().recomponer(ImagenesDePrueba.jpgConExif(400, 200, orientacion)).de(TamanoDeImagen.LADO_1200));
            boolean intercambia = orientacion >= 5;
            assertThat(r.getWidth()).as("orientacion %d".formatted(orientacion)).isEqualTo(intercambia ? 200 : 400);
            assertThat(r.getHeight()).isEqualTo(intercambia ? 400 : 200);
        }
    }

    @Test
    void la_salida_no_trae_exif_ni_gps_ni_el_texto_del_exif() {
        ImagenRecompuesta r = procesador().recomponer(ImagenesDePrueba.jpgConExif(1000, 800, 6));
        for (TamanoDeImagen t : TamanoDeImagen.values()) {
            byte[] salida = r.de(t);
            assertThat(ImagenesDePrueba.contiene(salida, "Exif")).isFalse();
            assertThat(ImagenesDePrueba.contiene(salida, ImagenesDePrueba.MODELO_DE_CELULAR)).isFalse();
            assertThat(ImagenesDePrueba.contiene(salida, ImagenesDePrueba.COORDENADA)).isFalse();
            assertThat(ImagenesDePrueba.contiene(salida, "EXIF")).isFalse();
            assertThat(ImagenesDePrueba.contiene(salida, "XMP")).isFalse();
        }
    }

    @Test
    void los_limites_se_cortan_con_la_cabecera_sin_decodificar() {
        ProcesadorDeImagenesImageIo p = procesador();
        assertThatThrownBy(() -> p.recomponer(ImagenesDePrueba.pngQueDiceMedir(60_000, 60_000))).isInstanceOf(ImagenDemasiadoGrande.class);
        assertThatThrownBy(() -> p.recomponer(ImagenesDePrueba.pngQueDiceMedir(8_001, 1))).isInstanceOf(ImagenDemasiadoGrande.class);
        assertThatThrownBy(() -> p.recomponer(ImagenesDePrueba.pngQueDiceMedir(1, 8_001))).isInstanceOf(ImagenDemasiadoGrande.class);
        assertThatThrownBy(() -> p.recomponer(ImagenesDePrueba.pngQueDiceMedir(7_000, 6_000))).isInstanceOf(ImagenDemasiadoGrande.class);
        // Con límites propios más chicos se nota que la comparación usa lo configurado.
        ProcesadorDeImagenesImageIo chico = new ProcesadorDeImagenesImageIo(100, 5_000L, 80, 1, Duration.ofSeconds(1));
        assertThatThrownBy(() -> chico.recomponer(ImagenesDePrueba.png(101, 10))).isInstanceOf(ImagenDemasiadoGrande.class);
        assertThatThrownBy(() -> chico.recomponer(ImagenesDePrueba.png(100, 51))).isInstanceOf(ImagenDemasiadoGrande.class);
        assertThat(chico.recomponer(ImagenesDePrueba.png(100, 50)).de(TamanoDeImagen.LADO_200)).isNotEmpty();
    }

    @Test
    void lo_dañado_es_400_y_lo_que_no_es_foto_es_415() {
        ProcesadorDeImagenesImageIo p = procesador();
        byte[] buena = ImagenesDePrueba.jpg(600, 400);
        assertThatThrownBy(() -> p.recomponer(java.util.Arrays.copyOf(buena, buena.length / 3))).isInstanceOf(ImagenInvalida.class);
        assertThatThrownBy(() -> p.recomponer(java.util.Arrays.copyOf(ImagenesDePrueba.png(400, 400), 50))).isInstanceOf(ImagenInvalida.class);
        assertThatThrownBy(() -> p.recomponer(ImagenesDePrueba.relleno(10_000))).isInstanceOf(ImagenInvalida.class);
        assertThatThrownBy(() -> p.recomponer(ImagenesDePrueba.ejecutable())).isInstanceOf(FormatoDeImagenNoSoportado.class);
        assertThatThrownBy(() -> p.recomponer(ImagenesDePrueba.heic())).isInstanceOf(FormatoDeImagenNoSoportado.class);
        assertThatThrownBy(() -> p.recomponer(new byte[0])).isInstanceOf(ImagenInvalida.class);
    }

    @Test
    void el_tope_de_concurrencia_hace_esperar_y_si_no_hay_turno_a_tiempo_es_503() throws Exception {
        // Un solo turno y una espera mínima: mientras una foto se decodifica, las demás agotan la espera.
        ProcesadorDeImagenesImageIo uno = new ProcesadorDeImagenesImageIo(8_000, 40_000_000L, 80, 1, Duration.ofMillis(1));
        byte[] pesada = ImagenesDePrueba.png(3000, 3000);
        ExecutorService hilos = Executors.newFixedThreadPool(6);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Integer>> futuros = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            futuros.add(hilos.submit(() -> {
                salida.await();
                try {
                    uno.recomponer(pesada);
                    return 200;
                } catch (ProcesadorSaturado e) {
                    return 503;
                }
            }));
        }
        salida.countDown();
        int buenas = 0;
        int saturadas = 0;
        for (Future<Integer> f : futuros) {
            if (f.get() == 200) {
                buenas++;
            } else {
                saturadas++;
            }
        }
        hilos.shutdownNow();
        assertThat(buenas).isGreaterThanOrEqualTo(1);
        assertThat(saturadas).as("con un solo turno y 1 ms de espera, alguna no alcanza").isGreaterThanOrEqualTo(1);
        // Y el turno se devuelve: después de todo eso una foto normal pasa.
        assertThat(new ProcesadorDeImagenesImageIo(8_000, 40_000_000L, 80, 1, Duration.ofSeconds(30)).recomponer(ImagenesDePrueba.jpg(100, 100)))
                .isNotNull();
    }

    @Test
    void con_espera_larga_todas_las_subidas_simultaneas_terminan_sin_pasar_del_tope() throws Exception {
        ProcesadorDeImagenesImageIo p = new ProcesadorDeImagenesImageIo(8_000, 40_000_000L, 80, 2, Duration.ofSeconds(120));
        byte[] foto = ImagenesDePrueba.jpg(1500, 1000);
        ExecutorService hilos = Executors.newFixedThreadPool(8);
        List<Future<ImagenRecompuesta>> futuros = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            futuros.add(hilos.submit(() -> p.recomponer(foto)));
        }
        for (Future<ImagenRecompuesta> f : futuros) {
            assertThat(f.get().de(TamanoDeImagen.LADO_600)).isNotEmpty();
        }
        hilos.shutdownNow();
    }

    @Test
    void parametros_sin_sentido_se_rechazan() {
        assertThatThrownBy(() -> new ProcesadorDeImagenesImageIo(0, 1, 80, 1, Duration.ofSeconds(1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProcesadorDeImagenesImageIo(1, 0, 80, 1, Duration.ofSeconds(1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProcesadorDeImagenesImageIo(1, 1, 0, 1, Duration.ofSeconds(1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProcesadorDeImagenesImageIo(1, 1, 101, 1, Duration.ofSeconds(1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProcesadorDeImagenesImageIo(1, 1, 80, 0, Duration.ofSeconds(1))).isInstanceOf(IllegalArgumentException.class);
    }

    /** Un procesador cuya decodificación (o su comprobación de arranque) falla como se le pida. */
    private static ProcesadorDeImagenesImageIo conFallo(Throwable alDecodificar) {
        return new ProcesadorDeImagenesImageIo(8_000, 40_000_000L, 80, 1, Duration.ofSeconds(1)) {
            @Override
            protected BufferedImage decodificar(byte[] entrada, mx.rutaluvianos.catalogo.domain.valor.FormatoDeImagen formato) {
                if (alDecodificar instanceof Error e) {
                    throw e;
                }
                throw (RuntimeException) alDecodificar;
            }
        };
    }

    @Test
    void sin_memoria_al_decodificar_es_503_de_texto_fijo_y_el_turno_se_devuelve() {
        ProcesadorDeImagenesImageIo p = conFallo(new OutOfMemoryError("Java heap space secreto"));
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> p.recomponer(ImagenesDePrueba.jpg(50, 50))).isInstanceOf(ProcesadorSaturado.class)
                    .satisfies(e -> assertThat(e.getMessage()).doesNotContain("secreto").doesNotContain("heap"));
        }
    }

    @Test
    void si_la_libreria_nativa_no_carga_es_503_de_texto_fijo_sin_rutas() {
        for (Throwable falla : new Throwable[] {new UnsatisfiedLinkError("/tmp/libwebp-imageio.so: no existe"),
                new NoClassDefFoundError("com/luciad/imageio/webp/WebPWriter"), new LinkageError("otra cosa")}) {
            ProcesadorDeImagenesImageIo p = conFallo(falla);
            assertThatThrownBy(() -> p.recomponer(ImagenesDePrueba.jpg(50, 50)))
                    .isInstanceOf(mx.rutaluvianos.catalogo.application.soporte.CodificadorNoDisponible.class)
                    .satisfies(e -> assertThat(e.getMessage()).doesNotContain("/tmp").doesNotContain("luciad").doesNotContain(".so"));
        }
    }

    @Test
    void al_arrancar_se_codifica_un_webp_de_prueba_y_si_falla_el_arranque_se_niega_con_mensaje_claro() {
        assertThatThrownBy(() -> new ProcesadorDeImagenesImageIo(8_000, 40_000_000L, 80, 1, Duration.ofSeconds(1)) {
            @Override
            protected void comprobarCodificador() {
                throw new UnsatisfiedLinkError("no carga");
            }
        }).isInstanceOf(IllegalStateException.class).hasMessageContaining("libwebp").hasMessageContaining("com.luciad.imageio.webp.tmpdir");
        boolean[] llamado = new boolean[1];
        new ProcesadorDeImagenesImageIo(8_000, 40_000_000L, 80, 1, Duration.ofSeconds(1)) {
            @Override
            protected void comprobarCodificador() {
                llamado[0] = true;
                super.comprobarCodificador();
            }
        };
        assertThat(llamado[0]).as("el constructor hace la comprobación").isTrue();
    }
}
