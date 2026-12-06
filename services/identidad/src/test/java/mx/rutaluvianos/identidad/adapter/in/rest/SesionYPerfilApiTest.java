package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.identidad.adapter.AplicacionIdentidad;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.PerfilRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SesionRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeInicio;
import mx.rutaluvianos.identidad.domain.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.error.CredencialesInvalidas;

/**
 * Contrato de la entrega 6d (docs/59 §3.5, §3.6, §3.6 bis, §3.7 y §9).
 *
 * <p>No usa una base falsa: arranca el contexto completo y Flyway contra un PostgreSQL 16 real
 * (Testcontainers). Recorre el flujo de verdad —registrar, activar, entrar, consultar el perfil y
 * salir— y comprueba lo que importa: que el token no queda en claro, que el perfil no lleva el
 * hash, que un token vencido o revocado da 401 y que cerrar dos veces no es un error.</p>
 *
 * <p>La activación se hace con SQL directo (correo y teléfono verificados) porque las pruebas de
 * la entrega 6c ya cubren ese flujo; aquí lo que se prueba es la sesión.</p>
 *
 * <p>Si Docker no responde, la clase se salta y el script la reporta como NO verificada; nunca se
 * finge que pasó (docs/56 §8).</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class SesionYPerfilApiTest {

    private static final String CORREO = "ana.sesion@correo.com";
    private static final String CONTRASENA = "una frase muy larga 2026";
    private static final String CONTRASENA_MALA = "no-es-mi-contrasena";
    private static final String TELEFONO = "7891234567";
    private static final String TELEFONO_COMPLETO = "+527891234567";
    private static final String DISPOSITIVO = "Chrome en Android";
    private static final String ORIGEN_PERMITIDO = "http://localhost:4200";

    /** 12 horas y 30 días, en segundos: las dos vigencias de docs/55 §2.2. */
    private static final long DOCE_HORAS = 43_200L;
    private static final long TREINTA_DIAS = 2_592_000L;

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
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void baseLimpia() {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
    }

    // ------------------------------------------------------------------
    // POST /v1/sesiones
    // ------------------------------------------------------------------

    @Test
    @DisplayName("login correcto: 200 con token de 32 bytes y en la base solo queda su SHA-256")
    void loginCorrectoGuardaSoloElHash() throws Exception {
        registrarYActivar();

        MvcResult respuesta = iniciar(CORREO, CONTRASENA, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.puedeComprar").value(true))
                .andExpect(jsonPath("$.puedeVender").value(false))
                .andExpect(jsonPath("$.motivoSuspension").value(org.hamcrest.Matchers.nullValue()))
                .andReturn();

        String valor = valorDe(respuesta);
        String guardado = jdbc.queryForObject(
                "SELECT token_hash FROM identidad.sesion", String.class);

        assertAll(
                () -> assertTrue(valor.matches("[A-Za-z0-9_-]{43}"),
                        "32 bytes en base64url sin relleno son 43 caracteres"),
                () -> assertNotEquals(valor, guardado, "el token no puede quedar en claro"),
                () -> assertEquals(huella(valor), guardado, "en la base va su SHA-256"),
                () -> assertEquals(64, guardado.length(), "SHA-256 en hexadecimal son 64"),
                () -> assertEquals(0, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion WHERE token_hash = ?",
                        Integer.class, valor), "el token en claro no está en la base"),
                () -> assertEquals(1, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion", Integer.class)));
    }

    @Test
    @DisplayName("correo inexistente y contraseña mala: mismo 401 con el texto exacto")
    void correoInexistenteYContrasenaMalaDanElMismo401() throws Exception {
        registrarYActivar();

        MvcResult mala = iniciar(CORREO, CONTRASENA_MALA, false)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"))
                .andExpect(content().string(not(containsString(CORREO))))
                .andReturn();
        MvcResult inexistente = iniciar("nadie@correo.com", CONTRASENA, false)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"))
                .andReturn();

        String detalleMala = campo(mala, "detail");
        String detalleInexistente = campo(inexistente, "detail");

        assertAll(
                () -> assertEquals(CredencialesInvalidas.MENSAJE, detalleMala),
                () -> assertEquals(detalleMala, detalleInexistente,
                        "el texto tiene que ser idéntico, no parecido"),
                () -> assertEquals(401, campoNumero(mala, "status")),
                () -> assertEquals(401, campoNumero(inexistente, "status")),
                () -> assertEquals(campo(mala, "codigo"), campo(inexistente, "codigo")),
                () -> assertEquals(0, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion", Integer.class),
                        "un intento fallido no abre sesión"));
    }

    @Test
    @DisplayName("cuenta bloqueada: 403 CUENTA_BLOQUEADA aunque la contraseña sea correcta")
    void cuentaBloqueadaEs403() throws Exception {
        registrar();
        jdbc.update("""
                UPDATE identidad.usuario
                SET estado = 'BLOQUEADO', bloqueado_en = now(), bloqueo_motivo = 'Fraude'
                WHERE correo = CAST(? AS citext)
                """, CORREO);

        iniciar(CORREO, CONTRASENA, false)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("CUENTA_BLOQUEADA"))
                .andExpect(content().string(not(containsString(CORREO))));

        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM identidad.sesion", Integer.class));
    }

    @Test
    @DisplayName("cuenta de baja: 401 con el mismo texto que una contraseña mala")
    void cuentaDeBajaEs401IgualQueContrasenaMala() throws Exception {
        registrar();
        jdbc.update("""
                UPDATE identidad.usuario
                SET estado = 'BAJA', baja_en = now(), baja_motivo = 'Ya no quiero la cuenta'
                WHERE correo = CAST(? AS citext)
                """, CORREO);

        MvcResult baja = iniciar(CORREO, CONTRASENA, false)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"))
                .andReturn();
        MvcResult mala = iniciar(CORREO, CONTRASENA_MALA, false)
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertAll(
                () -> assertEquals(CredencialesInvalidas.MENSAJE, campo(baja, "detail")),
                () -> assertEquals(campo(mala, "detail"), campo(baja, "detail")),
                () -> assertEquals(0, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion", Integer.class)));
    }

    @Test
    @DisplayName("cinco fallos: el sexto intento es 429 con reintentarEnSegundos y el contador vive en intento_login")
    void cincoFallosDan429() throws Exception {
        registrarYActivar();

        for (int fallo = 1; fallo <= 5; fallo++) {
            iniciar(CORREO, CONTRASENA_MALA, false)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
        }

        iniciar(CORREO, CONTRASENA, false)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.codigo").value("DEMASIADOS_INTENTOS"))
                .andExpect(jsonPath("$.reintentarEnSegundos").value(900));

        assertAll(
                () -> assertEquals(5, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.intento_login WHERE NOT exito",
                        Integer.class), "los fallos tienen que quedar contados"),
                () -> assertEquals(0, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion", Integer.class),
                        "el freno no abre sesión"));
    }

    @Test
    @DisplayName("recordarme: 30 días con él y 12 horas sin él, en la respuesta y en la base")
    void recordarmeAlargaLaSesion() throws Exception {
        registrarYActivar();

        MvcResult normal = iniciar(CORREO, CONTRASENA, false)
                .andExpect(status().isOk()).andReturn();
        MvcResult recordada = iniciar(CORREO, CONTRASENA, true)
                .andExpect(status().isOk()).andReturn();

        List<Long> vigencias = jdbc.query("""
                SELECT EXTRACT(EPOCH FROM (expira_en - creado_en))::bigint
                FROM identidad.sesion ORDER BY creado_en
                """, (fila, numero) -> fila.getLong(1));

        Instant ahora = Instant.now();
        assertAll(
                () -> assertEquals(List.of(DOCE_HORAS, TREINTA_DIAS), vigencias,
                        "la base tiene que guardar 12 h y 30 días exactos"),
                () -> assertTrue(entre(expiraDe(normal), ahora.plusSeconds(DOCE_HORAS - 300),
                        ahora.plusSeconds(DOCE_HORAS + 300)),
                        "expiraEn normal debe caer a 12 h de ahora"),
                () -> assertTrue(expiraDe(recordada).isAfter(ahora.plusSeconds(TREINTA_DIAS - 300)),
                        "expiraEn con recordarme debe caer a 30 días de ahora"),
                () -> assertNotEquals(valorDe(normal), valorDe(recordada),
                        "cada entrada abre su propia sesión"));
    }

    // ------------------------------------------------------------------
    // GET /v1/usuarios/yo
    // ------------------------------------------------------------------

    @Test
    @DisplayName("perfil con token válido: 200 con los campos exactos de §3.7 y sin contrasenaHash")
    void perfilConTokenValidoDevuelveLosCamposExactos() throws Exception {
        registrarYActivar();
        String valor = entrar();

        MvcResult respuesta = mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + valor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Ana"))
                .andExpect(jsonPath("$.apellidos").value("López Ramírez"))
                .andExpect(jsonPath("$.correo").value(CORREO))
                .andExpect(jsonPath("$.telefono").value(TELEFONO_COMPLETO))
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.nivelConfianza").value(0))
                .andExpect(jsonPath("$.correoVerificado").value(true))
                .andExpect(jsonPath("$.telefonoVerificado").value(true))
                .andExpect(jsonPath("$.fechaNacimiento").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.aceptaMarketing").value(false))
                .andExpect(jsonPath("$.creadoEn").exists())
                .andExpect(jsonPath("$.puedeComprar").value(true))
                .andExpect(jsonPath("$.puedeVender").value(false))
                .andReturn();

        String cuerpo = respuesta.getResponse().getContentAsString(StandardCharsets.UTF_8);
        Set<String> campos = camposDe(respuesta);

        assertAll(
                () -> assertEquals(Set.of("id", "nombre", "apellidos", "correo", "telefono",
                        "estado", "nivelConfianza", "correoVerificado", "telefonoVerificado",
                        "fechaNacimiento", "aceptaMarketing", "creadoEn", "puedeComprar",
                        "puedeVender"), campos, "ni un campo de más ni uno de menos"),
                () -> assertTrue(Instant.parse(campo(respuesta, "creadoEn")).isBefore(
                        Instant.now().plusSeconds(1))),
                () -> assertFalse(cuerpo.contains("contrasenaHash")),
                () -> assertFalse(cuerpo.contains("contrasena")),
                () -> assertFalse(cuerpo.contains("$argon2")),
                () -> assertFalse(cuerpo.contains("bloqueoMotivo")),
                () -> assertFalse(cuerpo.contains("calificacionInterna")));
    }

    @Test
    @DisplayName("perfil sin token, inventado, vencido o revocado: los cuatro son 401; el preflight sigue pasando")
    void perfilSinSesionValidaEs401() throws Exception {
        registrarYActivar();

        mvc.perform(get("/v1/usuarios/yo"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));

        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer inventado"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));

        String vencido = entrar();
        jdbc.update("""
                UPDATE identidad.sesion
                SET creado_en = now() - interval '12 hours',
                    expira_en = now() - interval '1 hour'
                WHERE token_hash = ?
                """, huella(vencido));
        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + vencido))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));

        String revocado = entrar();
        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + revocado))
                .andExpect(status().isNoContent());
        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + revocado))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));

        // El filtro no puede romper el OPTIONS del preflight (docs/59 §3.6 bis).
        mvc.perform(options("/v1/usuarios/yo")
                        .header(HttpHeaders.ORIGIN, ORIGEN_PERMITIDO)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        ORIGEN_PERMITIDO));
    }

    // ------------------------------------------------------------------
    // DELETE /v1/sesiones/actual
    // ------------------------------------------------------------------

    @Test
    @DisplayName("cerrar sesión: 204, revocada_en en la base y el token deja de servir (401)")
    void cerrarSesionDejaElTokenInservible() throws Exception {
        registrarYActivar();
        String valor = entrar();

        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + valor))
                .andExpect(status().isNoContent());

        assertNotNull(jdbc.queryForObject(
                "SELECT revocada_en FROM identidad.sesion WHERE token_hash = ?",
                java.sql.Timestamp.class, huella(valor)),
                "el cierre tiene que dejar fecha de revocación");

        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + valor))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));
    }

    @Test
    @DisplayName("cerrar dos veces: 204 las dos veces, no es un error")
    void cerrarDosVecesEs204() throws Exception {
        registrarYActivar();
        String valor = entrar();

        for (int cierre = 1; cierre <= 2; cierre++) {
            mvc.perform(delete("/v1/sesiones/actual")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + valor))
                    .andExpect(status().isNoContent());
        }

        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NOT NULL",
                Integer.class));
    }

    @Test
    @DisplayName("cerrar una sesión no cierra las demás: la otra sigue dando 200")
    void cerrarUnaSesionNoCierraLasDemas() throws Exception {
        registrarYActivar();
        String primera = entrar();
        String segunda = entrar();

        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + primera))
                .andExpect(status().isNoContent());

        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + segunda))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correo").value(CORREO));

        assertAll(
                () -> assertEquals(1, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NOT NULL",
                        Integer.class)),
                () -> assertEquals(1, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NULL",
                        Integer.class)));
    }

    // ------------------------------------------------------------------
    // Rutas públicas con un Bearer viejo (hallazgo de la revisión de 6d)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("un token revocado en la cabecera no impide volver a entrar")
    void tokenViejoNoImpideEntrar() throws Exception {
        registrarYActivar();
        String viejo = entrar();
        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo))
                .andExpect(status().isNoContent());

        // El cliente que guardó el token y lo manda en todas las llamadas debe poder re-entrar.
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("correo", CORREO);
        cuerpo.put("contrasena", CONTRASENA);
        cuerpo.put("recordarme", false);
        cuerpo.put("dispositivo", DISPOSITIVO);
        mvc.perform(post("/v1/sesiones")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(cuerpo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    @DisplayName("un token revocado no impide pedir un código (ruta pública)")
    void tokenViejoNoImpidePedirCodigo() throws Exception {
        registrarYActivar();
        String viejo = entrar();
        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo))
                .andExpect(status().isNoContent());

        mvc.perform(post("/v1/codigos")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificador\":\"" + CORREO + "\",\"tipo\":\"VERIFICAR_CORREO\"}"))
                .andExpect(status().isAccepted());
    }

    @Test
    @DisplayName("la ruta que exige sesión sigue rechazando el token revocado")
    void rutaProtegidaSigueRechazandoElTokenViejo() throws Exception {
        registrarYActivar();
        String viejo = entrar();
        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo))
                .andExpect(status().isNoContent());

        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));
    }

    // ------------------------------------------------------------------
    // Política de toString (PII)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("toString del login y del perfil: sin token y con los datos personales enmascarados")
    void toStringNoLlevaElTokenNiLosDatosCompletos() {
        String credencial = "token-de-prueba-que-no-debe-salir";
        SesionRespuesta sesion = new SesionRespuesta(credencial, Instant.parse("2026-12-06T10:15:00Z"),
                EstadoUsuario.ACTIVO, true, false, null);
        PerfilRespuesta perfil = new PerfilRespuesta(
                "6f1c2a9e-0000-0000-0000-000000000000", "Ana", "López Ramírez",
                CORREO, TELEFONO_COMPLETO, "ACTIVO", 0, true, true, null, false,
                Instant.parse("2026-12-05T10:00:00Z"), true, false);
        SolicitudDeInicio solicitud = new SolicitudDeInicio(CORREO, CONTRASENA, false,
                DISPOSITIVO);

        assertAll(
                () -> assertFalse(sesion.toString().contains(credencial),
                        "un log con el token es una sesión regalada"),
                () -> assertTrue(sesion.toString().contains("token oculto")),
                () -> assertFalse(perfil.toString().contains(CORREO),
                        "el correo completo es un dato personal"),
                () -> assertFalse(perfil.toString().contains(TELEFONO_COMPLETO),
                        "el teléfono completo es un dato personal"),
                () -> assertFalse(perfil.toString().contains("Ana"), "el nombre se oculta"),
                () -> assertTrue(perfil.toString().contains("an***@correo.com")),
                () -> assertTrue(perfil.toString().contains("+5***67")),
                () -> assertFalse(solicitud.toString().contains(CONTRASENA),
                        "la contraseña nunca se imprime"));
    }

    // ------------------------------------------------------------------
    // Peticiones y datos de prueba
    // ------------------------------------------------------------------

    private void registrar() throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", "Ana");
        campos.put("apellidos", "López Ramírez");
        campos.put("correo", CORREO);
        campos.put("telefono", TELEFONO);
        campos.put("contrasena", CONTRASENA);
        campos.put("aceptaMarketing", false);
        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(campos)))
                .andExpect(status().isCreated());
    }

    /** Deja la cuenta ya verificada, como si hubiera completado la entrega 6c. */
    private void registrarYActivar() throws Exception {
        registrar();
        jdbc.update("""
                UPDATE identidad.usuario
                SET estado = 'ACTIVO', correo_verificado_en = now(), telefono_verificado_en = now()
                WHERE correo = CAST(? AS citext)
                """, CORREO);
    }

    private ResultActions iniciar(String correo, String contrasena, boolean recordarme)
            throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", correo);
        campos.put("contrasena", contrasena);
        campos.put("recordarme", recordarme);
        campos.put("dispositivo", DISPOSITIVO);
        return mvc.perform(post("/v1/sesiones")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)));
    }

    private String entrar() throws Exception {
        return valorDe(iniciar(CORREO, CONTRASENA, false)
                .andExpect(status().isOk())
                .andReturn());
    }

    private String valorDe(MvcResult respuesta) throws Exception {
        return campo(respuesta, "token");
    }

    private Instant expiraDe(MvcResult respuesta) throws Exception {
        JsonNode cuerpo = json.readTree(respuesta.getResponse().getContentAsByteArray());
        return Instant.parse(cuerpo.get("expiraEn").asText());
    }

    private String campo(MvcResult respuesta, String nombre) throws Exception {
        return json.readTree(respuesta.getResponse().getContentAsByteArray())
                .get(nombre).asText();
    }

    private int campoNumero(MvcResult respuesta, String nombre) throws Exception {
        return json.readTree(respuesta.getResponse().getContentAsByteArray())
                .get(nombre).asInt();
    }

    private Set<String> camposDe(MvcResult respuesta) throws Exception {
        List<String> nombres = new ArrayList<>();
        json.readTree(respuesta.getResponse().getContentAsByteArray())
                .fieldNames().forEachRemaining(nombres::add);
        return Set.copyOf(nombres);
    }

    private static boolean entre(Instant valor, Instant desde, Instant hasta) {
        return !valor.isBefore(desde) && !valor.isAfter(hasta);
    }

    /** SHA-256 calculado aparte, para comprobar la huella sin llamar al código de producción. */
    private static String huella(String valor) {
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256")
                    .digest(valor.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen);
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException(imposible);
        }
    }
}
