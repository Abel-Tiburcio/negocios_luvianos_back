package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.junit.jupiter.api.extension.ExtendWith;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.adapter.out.imagen.ProcesadorDeImagenesImageIo;
import mx.rutaluvianos.catalogo.application.port.salida.ProcesadorDeImagenes;
import mx.rutaluvianos.catalogo.domain.valor.FormatoDeImagen;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.ImagenesDePrueba;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * Revisión H3 y H4: si el decodificador se queda sin memoria o la librería nativa de WebP no carga, la API responde 503
 * SERVICIO_NO_DISPONIBLE de texto fijo, sin filtrar datos y sin dejar filas ni archivos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@Import(ImagenesFallosDeLibreriaApiTest.ProcesadorQueFalla.class)
class ImagenesFallosDeLibreriaApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();
    private static final Path CARPETA = carpeta();
    private static final AtomicReference<Throwable> FALLA = new AtomicReference<>();

    private static Path carpeta() {
        try {
            return Files.createTempDirectory("fotos-libreria-");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @TestConfiguration
    static class ProcesadorQueFalla {
        @Bean
        @Primary
        ProcesadorDeImagenes procesadorQueFalla() {
            return new ProcesadorDeImagenesImageIo(8_000, 40_000_000L, 80, 1, Duration.ofSeconds(5)) {
                @Override
                protected BufferedImage decodificar(byte[] entrada, FormatoDeImagen formato) {
                    Throwable falla = FALLA.get();
                    if (falla instanceof Error e) {
                        throw e;
                    }
                    return super.decodificar(entrada, formato);
                }
            };
        }
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.imagenes.carpeta", CARPETA::toString);
    }

    @AfterAll
    static void apagar() {
        ImagenesDePrueba.borrarRecursivo(CARPETA);
        IDENTIDAD.close();
    }

    @AfterEach
    void sanar() {
        FALLA.set(null);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private void comprobar(Throwable falla, CapturedOutput salida) throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivo(BASE, "Libreria %s".formatted(UUID.randomUUID().toString().substring(0, 6)));
        String token = "Bearer %s".formatted(TokensDePrueba.acceso(PAR, "dueno:%s".formatted(negocio)));
        String producto = json.readTree(mvc.perform(post("/v1/negocios/%s/productos".formatted(negocio)).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Galletas\"}")).andReturn().getResponse().getContentAsString())
                .get("id").asText();
        FALLA.set(falla);
        MvcResult r = mvc.perform(multipart("/v1/negocios/%s/productos/%s/imagenes".formatted(negocio, producto))
                .file(new MockMultipartFile("archivo", "f.jpg", "image/jpeg", ImagenesDePrueba.jpg(300, 200)))
                .header("Authorization", token)).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(503);
        String cuerpo = r.getResponse().getContentAsString();
        assertThat(json.readTree(cuerpo).get("codigo").asText()).isEqualTo("SERVICIO_NO_DISPONIBLE");
        assertThat(cuerpo).doesNotContain("heap").doesNotContain("Error").doesNotContain("luciad").doesNotContain("libwebp")
                .doesNotContain(".so").doesNotContain("/tmp").doesNotContain("Exception").doesNotContain(CARPETA.toString());
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.imagen_producto WHERE negocio_id = '%s'".formatted(negocio))).isZero();
        assertThat(ImagenesDePrueba.archivosEn(CARPETA.resolve(negocio.toString()))).isZero();
        assertThat(salida.getAll()).doesNotContain("Java heap space secreto").doesNotContain("Bearer ");
        // Sanada la causa, la misma foto entra: el turno del semáforo se devolvió.
        FALLA.set(null);
        MvcResult bien = mvc.perform(multipart("/v1/negocios/%s/productos/%s/imagenes".formatted(negocio, producto))
                .file(new MockMultipartFile("archivo", "f.jpg", "image/jpeg", ImagenesDePrueba.jpg(300, 200)))
                .header("Authorization", token)).andReturn();
        assertThat(bien.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void h3_sin_memoria_al_decodificar_da_503_sin_filtrar_nada_ni_dejar_filas_o_archivos(CapturedOutput salida) throws Exception {
        comprobar(new OutOfMemoryError("Java heap space secreto"), salida);
    }

    @Test
    void h4_si_la_libreria_nativa_no_carga_da_503_de_texto_fijo(CapturedOutput salida) throws Exception {
        comprobar(new UnsatisfiedLinkError("/tmp/webp-secreto/libwebp-imageio.so: cannot open"), salida);
    }

    @Test
    void h4_una_clase_de_la_libreria_que_no_se_encuentra_tambien_es_503(CapturedOutput salida) throws Exception {
        comprobar(new NoClassDefFoundError("com/luciad/imageio/webp/WebPWriter"), salida);
    }
}
