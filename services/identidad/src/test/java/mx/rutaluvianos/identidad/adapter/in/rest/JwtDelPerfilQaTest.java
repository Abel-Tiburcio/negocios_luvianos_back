package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.identidad.AplicacionIdentidad;

/**
 * §8 {@code conPerfilQaVenceEnDoceHoras}: con el perfil {@code qa}, {@code exp - iat = 43 200 s}.
 *
 * <p>Es la única diferencia del perfil {@code qa} (docs/70 §2): el acceso dura 12 horas para poder
 * probar la app sin volver a entrar. Se comprueba contra el token real que emite el servicio, no
 * contra la propiedad: si alguien cambia {@code application-qa.yml} por una propiedad que no llega
 * al codificador, esta prueba falla.</p>
 *
 * <p>Que ese perfil no pueda arrancar en producción lo vigila {@link GuardiaDeEntornoTest}.</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@ActiveProfiles("qa")
@Testcontainers(disabledWithoutDocker = true)
class JwtDelPerfilQaTest {

    private static final String CORREO = "qa.sesion@correo.com";
    private static final String CONTRASENA = "una frase de qa 2026";
    private static final String TELEFONO = "7891234500";

    /** 12 horas en segundos: la vigencia del acceso en QA (docs/70 §2). */
    private static final long DOCE_HORAS = 43_200L;

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("rutaluvianos")
                    .withUsername("rutaluvianos")
                    .withPassword("rutaluvianos_dev");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", POSTGRES::getUsername);
        registro.add("spring.datasource.password", POSTGRES::getPassword);
        registro.add("spring.flyway.schemas", () -> "identidad");
        registro.add("spring.flyway.default-schema", () -> "identidad");
        registro.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registro.add("spring.jpa.open-in-view", () -> "false");
        registro.add("rutaluvianos.jwt.secreto", () -> SecretoDeJwtDePrueba.VALOR);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${rutaluvianos.jwt.acceso-ttl}")
    private Duration vigenciaDelAcceso;

    @Test
    @DisplayName("§8 conPerfilQaVenceEnDoceHoras: exp - iat = 43 200 s con el perfil qa")
    void conPerfilQaVenceEnDoceHoras() throws Exception {
        registrarYActivar();

        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", CORREO);
        campos.put("contrasena", CONTRASENA);
        campos.put("recordarme", false);
        campos.put("dispositivo", "Chrome en Android de qa");
        MvcResult respuesta = mvc.perform(post("/v1/sesiones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(campos)))
                .andExpect(status().isOk())
                .andReturn();

        String acceso = json.readTree(respuesta.getResponse().getContentAsByteArray())
                .get("token").asText();
        var claims = json.readTree(new String(
                Base64.getUrlDecoder().decode(acceso.split("\\.")[1]), StandardCharsets.UTF_8));
        long iat = claims.get("iat").asLong();
        long exp = claims.get("exp").asLong();

        assertAll(
                () -> assertEquals(DOCE_HORAS, exp - iat,
                        "en qa el acceso dura 12 horas, no 15 minutos (docs/70 §2)"),
                () -> assertEquals(DOCE_HORAS, vigenciaDelAcceso.toSeconds(),
                        "application-qa.yml tiene que ser el que fija la vigencia"),
                () -> assertTrue(Math.abs(iat - Instant.now().getEpochSecond()) <= 60));
    }

    private void registrarYActivar() throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", "Qa");
        campos.put("apellidos", "De Pruebas");
        campos.put("correo", CORREO);
        campos.put("telefono", TELEFONO);
        campos.put("contrasena", CONTRASENA);
        campos.put("aceptaMarketing", false);
        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(campos)))
                .andExpect(status().isCreated());
        jdbc.update("""
                UPDATE identidad.usuario
                SET estado = 'ACTIVO', correo_verificado_en = now(), telefono_verificado_en = now()
                WHERE correo = CAST(? AS citext)
                """, CORREO);
    }
}
