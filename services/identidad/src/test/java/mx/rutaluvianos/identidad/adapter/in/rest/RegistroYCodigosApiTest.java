package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.identidad.AplicacionIdentidad;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;

/**
 * Contrato de los dos primeros endpoints reales (entrega 6b, docs/59 §3.1, §3.2 y §6).
 *
 * <p>No usa una base falsa: arranca el contexto completo y Flyway contra un PostgreSQL 16 real
 * (Testcontainers). Comprueba lo que de verdad importa de una entrega HTTP: que el registro
 * quede <strong>en la base</strong> con la contraseña hasheada, que la respuesta no filtre
 * secretos, que los duplicados sean 409 y que pedir un código responda
 * <strong>exactamente igual</strong> exista o no la cuenta (decisión 136).</p>
 *
 * <p>Si Docker no responde, la clase se salta y el script la reporta como NO verificada; nunca
 * se finge que pasó (docs/56 §8).</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class RegistroYCodigosApiTest {

    private static final String CORREO = "ana.prueba@correo.com";
    private static final String CORREO_ENMASCARADO = "an***@correo.com";
    private static final String OTRO_CORREO = "luis.prueba@correo.com";
    private static final String TELEFONO = "+527891234567";
    private static final String OTRO_TELEFONO = "+527891234568";
    private static final String CONTRASENA = "una frase muy larga 2026";
    private static final String CONTRASENA_CORTA = "corta";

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
    private RepositorioUsuarios usuarios;

    @Autowired
    private ServicioHash servicioHash;

    @BeforeEach
    void baseLimpia() {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
    }

    // ------------------------------------------------------------------
    // Registro
    // ------------------------------------------------------------------

    @Test
    @DisplayName("registro correcto: 201, correo enmascarado y el usuario existe en la base")
    void registroCorrectoGuardaEnLaBase() throws Exception {
        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro(CORREO, TELEFONO, CONTRASENA)))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string(FiltroDeTraza.CABECERA,
                        matchesPattern("[0-9a-f]{8}")))
                .andExpect(jsonPath("$.id").value(matchesPattern(
                        "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.correo").value(CORREO_ENMASCARADO))
                .andExpect(jsonPath("$.mensaje")
                        .value("Te enviamos un código a tu correo para activar la cuenta"));

        // La fila de verdad, leída por el repositorio (no por la respuesta HTTP).
        Usuario guardado = usuarios.buscarPorCorreo(new Correo(CORREO)).orElseThrow();
        assertEquals("Ana", guardado.nombre().nombre());
        assertEquals(TELEFONO, guardado.telefono().valor());
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM identidad.usuario WHERE correo = CAST(? AS citext)",
                Integer.class, CORREO));

        // La contraseña quedó hasheada con Argon2id y sigue siendo verificable.
        String hash = guardado.contrasenaHash();
        assertNotEquals(CONTRASENA, hash, "la contraseña no puede guardarse en claro");
        assertTrue(hash.startsWith("$argon2id$"), "el hash debe ser Argon2id: " + hash);
        assertTrue(servicioHash.coincide(CONTRASENA, hash), "el hash debe verificar la contraseña");
        assertFalse(servicioHash.coincide("otra contraseña cualquiera", hash));
    }

    @Test
    @DisplayName("la respuesta del registro no lleva contraseña, hash ni correo completo")
    void laRespuestaNoFiltraSecretos() throws Exception {
        String cuerpo = mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro(CORREO, TELEFONO, CONTRASENA)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        String hash = usuarios.buscarPorCorreo(new Correo(CORREO)).orElseThrow().contrasenaHash();
        assertFalse(cuerpo.contains(CONTRASENA), "la contraseña no puede aparecer");
        assertFalse(cuerpo.contains(hash), "el hash no puede aparecer");
        assertFalse(cuerpo.contains("argon2"), "el algoritmo del hash no se anuncia");
        assertFalse(cuerpo.contains(CORREO), "el correo completo no puede aparecer");
        assertTrue(cuerpo.contains(CORREO_ENMASCARADO), "el correo debe ir enmascarado");
        assertFalse(cuerpo.contains(TELEFONO), "el teléfono completo no puede aparecer");
    }

    @Test
    @DisplayName("correo repetido: 409 CORREO_YA_REGISTRADO sin revelar el correo")
    void correoRepetidoEs409() throws Exception {
        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro(CORREO, TELEFONO, CONTRASENA)))
                .andExpect(status().isCreated());

        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro(CORREO, OTRO_TELEFONO, CONTRASENA)))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("CORREO_YA_REGISTRADO"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")))
                .andExpect(content().string(not(containsString(CORREO))))
                .andExpect(content().string(not(containsString(CONTRASENA))));

        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario",
                Integer.class));
    }

    @Test
    @DisplayName("teléfono repetido: 409 TELEFONO_YA_REGISTRADO")
    void telefonoRepetidoEs409() throws Exception {
        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro(CORREO, TELEFONO, CONTRASENA)))
                .andExpect(status().isCreated());

        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro(OTRO_CORREO, TELEFONO, CONTRASENA)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("TELEFONO_YA_REGISTRADO"))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")));

        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario",
                Integer.class));
    }

    @Test
    @DisplayName("contraseña corta: 400 CONTRASENA_DEBIL y no se guarda nada")
    void contrasenaCortaEs400() throws Exception {
        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro(CORREO, TELEFONO, CONTRASENA_CORTA)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("CONTRASENA_DEBIL"))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")));

        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario",
                Integer.class));
    }

    // ------------------------------------------------------------------
    // Códigos
    // ------------------------------------------------------------------

    @Test
    @DisplayName("pedir código responde igual con cuenta real y con correo inexistente")
    void codigoRespondeIgualExistaONoLaCuenta() throws Exception {
        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro(CORREO, TELEFONO, CONTRASENA)))
                .andExpect(status().isCreated());

        MvcResult conCuenta = mvc.perform(post("/v1/codigos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codigo(CORREO)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.enviado").value(true))
                .andExpect(jsonPath("$.canal").value("CORREO"))
                .andReturn();

        String correoInexistente = "no.existe@correo.com";
        MvcResult sinCuenta = mvc.perform(post("/v1/codigos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codigo(correoInexistente)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.enviado").value(true))
                .andExpect(jsonPath("$.canal").value("CORREO"))
                .andReturn();

        String cuerpoConCuenta =
                conCuenta.getResponse().getContentAsString(StandardCharsets.UTF_8);
        String cuerpoSinCuenta =
                sinCuenta.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(cuerpoConCuenta, cuerpoSinCuenta,
                "la respuesta no puede delatar si la cuenta existe (decisión 136)");
        assertFalse(cuerpoConCuenta.contains(CORREO));
        assertFalse(cuerpoConCuenta.contains(correoInexistente));
    }

    // ------------------------------------------------------------------
    // Borde HTTP
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Content-Type text/plain en el POST: 415 FORMATO_NO_SOPORTADO")
    void contentTypeTextoPlanoEs415() throws Exception {
        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(registro(CORREO, TELEFONO, CONTRASENA)))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("FORMATO_NO_SOPORTADO"))
                .andExpect(jsonPath("$.status").value(415))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")));
    }

    @Test
    @DisplayName("JSON mal formado: 400 PETICION_INVALIDA sin detalle de Jackson")
    void jsonMalFormadoEs400() throws Exception {
        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\": [esto no es json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PETICION_INVALIDA"))
                .andExpect(content().string(not(containsString("Jackson"))))
                .andExpect(content().string(not(containsString("JsonParseException"))));
    }

    @Test
    @DisplayName("parámetro de tipo inválido en una ruta de prueba: 400 PETICION_INVALIDA")
    void parametroDeTipoInvalidoEs400() throws Exception {
        // La ruta de prueba no es pública (docs/70 §4: solo el registro, los códigos, las
        // verificaciones y las sesiones lo son), así que se pide con un principal ya autenticado:
        // aquí lo que se prueba es el 400 del framework, no la puerta.
        mvc.perform(get("/prueba/numero").param("valor", "no-es-un-numero")
                        .with(SecurityMockMvcRequestPostProcessors.jwt()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PETICION_INVALIDA"))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")));
    }

    // ------------------------------------------------------------------
    // Cuerpos de prueba
    // ------------------------------------------------------------------

    private String registro(String correo, String telefono, String contrasena) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", "Ana");
        campos.put("apellidos", "López Ramírez");
        campos.put("correo", correo);
        campos.put("telefono", telefono);
        campos.put("contrasena", contrasena);
        campos.put("aceptaMarketing", false);
        return json.writeValueAsString(campos);
    }

    private String codigo(String identificador) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("identificador", identificador);
        campos.put("tipo", "VERIFICAR_CORREO");
        return json.writeValueAsString(campos);
    }
}
