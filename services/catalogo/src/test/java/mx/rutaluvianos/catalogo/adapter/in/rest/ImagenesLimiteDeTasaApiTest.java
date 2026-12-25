package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.ImagenesDePrueba;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/** F20: las subidas de fotos usan el mismo límite por persona y por IP del servicio; un 429 no se audita (decisión 274). */
@SpringBootTest
@AutoConfigureMockMvc
class ImagenesLimiteDeTasaApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();
    private static final Path CARPETA = carpeta();

    private static Path carpeta() {
        try {
            return Files.createTempDirectory("fotos-tasa-");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.jwt.jwks-cache-ttl", () -> "PT1H");
        registro.add("rutaluvianos.imagenes.carpeta", CARPETA::toString);
        registro.add("rutaluvianos.limite-de-tasa.por-ip.maximo", () -> "1000");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.ventana", () -> "PT1H");
        registro.add("rutaluvianos.limite-de-tasa.por-usuario.maximo", () -> "12");
        registro.add("rutaluvianos.limite-de-tasa.por-usuario.ventana", () -> "PT1H");
    }

    @AfterAll
    static void apagar() {
        ImagenesDePrueba.borrarRecursivo(CARPETA);
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Test
    void f20_treinta_subidas_seguidas_de_la_misma_persona_se_cortan_con_429_y_el_429_no_se_audita() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivoConPlan(BASE, "Tasa", null, null);
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.limite_de_plan_negocio SET max_fotos = 2 WHERE negocio_id = '%s'".formatted(negocio));
        UUID usuario = UUID.randomUUID();
        String token = "Bearer %s".formatted(TokensDePrueba.acceso(PAR, usuario, "dueno:%s".formatted(negocio)));
        // La creación del producto cuenta en el límite de la persona (1 de las 12).
        MvcResult creado = mvc.perform(post("/v1/negocios/%s/productos".formatted(negocio)).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Galletas\"}")).andReturn();
        String producto = json.readTree(creado.getResponse().getContentAsString()).get("id").asText();
        int creadas = 0;
        int conflictos = 0;
        int cortadas = 0;
        long auditoriasAlPrimer429 = -1;
        for (int i = 0; i < 30; i++) {
            MvcResult r = mvc.perform(multipart("/v1/negocios/%s/productos/%s/imagenes".formatted(negocio, producto))
                    .file(new MockMultipartFile("archivo", "f.jpg", "image/jpeg", ImagenesDePrueba.jpg(60 + i, 60)))
                    .header("Authorization", token).with(p -> {
                        p.setRemoteAddr("203.0.113.9");
                        return p;
                    })).andReturn();
            switch (r.getResponse().getStatus()) {
                case 201 -> creadas++;
                case 409 -> conflictos++;
                case 429 -> {
                    cortadas++;
                    assertThat(Long.parseLong(r.getResponse().getHeader("Retry-After"))).isGreaterThanOrEqualTo(1);
                    if (auditoriasAlPrimer429 < 0) {
                        auditoriasAlPrimer429 = auditorias(negocio);
                    }
                }
                default -> throw new AssertionError("estado inesperado %d".formatted(r.getResponse().getStatus()));
            }
        }
        assertThat(creadas).isEqualTo(2);
        assertThat(conflictos).isEqualTo(9);
        assertThat(cortadas).isEqualTo(19);
        assertThat(auditorias(negocio)).as("los 429 no escriben auditoría").isEqualTo(auditoriasAlPrimer429);
        // Y el 429 llegó antes de tocar la base: ni filas ni archivos de más.
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.imagen_producto WHERE producto_id = '%s'".formatted(producto))).isEqualTo(2);
        assertThat(ImagenesDePrueba.archivosEn(CARPETA.resolve(negocio.toString()))).isEqualTo(6);
    }

    private static long auditorias(UUID negocio) {
        return EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s'".formatted(negocio));
    }
}
