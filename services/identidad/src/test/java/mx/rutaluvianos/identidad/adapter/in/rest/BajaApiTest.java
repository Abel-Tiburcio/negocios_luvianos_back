package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.identidad.AplicacionIdentidad;
import mx.rutaluvianos.identidad.application.caso.DarDeBajaUsuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Decisión 204: dar de baja una cuenta <strong>mata en el acto sus sesiones vivas</strong>.
 *
 * <p>Dar de baja todavía no tiene endpoint (el panel de administración llega en 7c), así que el caso
 * de uso se invoca directamente sobre el contexto completo —Flyway y un PostgreSQL 16 real—, con la
 * misma persona que acaba de entrar. Lo que se prueba es el contrato de la API: el access token que
 * valía antes de la baja responde <strong>401</strong> en la petición siguiente, aunque su firma siga
 * siendo buena y no haya vencido; sin la lista negra seguiría sirviendo hasta 15 minutos (12 h en
 * {@code qa}) con los roles viejos dentro del claim.</p>
 *
 * <p>Si Docker no responde, la clase se salta y el script la reporta como NO verificada: nunca se
 * finge que pasó (docs/56 §8).</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class BajaApiTest {

    private static final String CONTRASENA = "una frase muy larga 2026";
    private static final String CORREO = "baja@negocio.com";
    private static final String TELEFONO = "7000000009";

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

    @Autowired
    private DarDeBajaUsuario darDeBaja;

    @BeforeEach
    void baseLimpia() {
        // CASCADE se lleva sesion y usuario_rol: cada prueba empieza de cero.
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
    }

    @Test
    @DisplayName("dar de baja mata la sesión en el acto: el access token anterior pasa a 401")
    void darDeBajaMataLaSesionEnElActo() throws Exception {
        UUID id = sembrarActiva().id();

        String acceso = login();
        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Ana"));

        darDeBaja.ejecutar(new UsuarioId(id), new UsuarioId(id), "Baja voluntaria");

        // El JWT sigue dentro de su vigencia, pero su sid quedó en la lista negra (decisión 204).
        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/v1/usuarios/yo/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isUnauthorized());

        Map<String, Object> guardado = jdbc.queryForMap(
                "SELECT estado FROM identidad.usuario WHERE id = ?", id);
        assertEquals("BAJA", guardado.get("estado"), "la cuenta quedó de baja");
    }

    /** Registra la persona por la API y la deja ACTIVA con verificación de correo y teléfono. */
    private Persona sembrarActiva() throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", "Ana");
        campos.put("apellidos", "Baja");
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
        UUID id = jdbc.queryForObject(
                "SELECT id FROM identidad.usuario WHERE correo = CAST(? AS citext)",
                UUID.class, CORREO);
        return new Persona(id);
    }

    private String login() throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", CORREO);
        campos.put("contrasena", CONTRASENA);
        campos.put("recordarme", false);
        campos.put("dispositivo", "Pruebas de baja");
        ResultActions respuesta = mvc.perform(post("/v1/sesiones")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)));
        MvcResult sesion = respuesta.andExpect(status().isOk()).andReturn();
        return json.readTree(sesion.getResponse().getContentAsByteArray())
                .get("token").asText();
    }

    /** Lo que devuelve sembrar: el id de la cuenta que se da de baja. */
    private record Persona(UUID id) {
    }
}
