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
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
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

import mx.rutaluvianos.identidad.AplicacionIdentidad;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.PerfilRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SesionRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeInicio;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.error.CredencialesInvalidas;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Contrato de la entrega 6d (docs/59 §3.5, §3.6, §3.7 y §9) <strong>migrado a JWT</strong> en 7b-1
 * (docs/70 §1, §5 y §8).
 *
 * <p>No usa una base falsa: arranca el contexto completo y Flyway contra un PostgreSQL 16 real
 * (Testcontainers). Recorre el flujo de verdad —registrar, activar, entrar, consultar el perfil y
 * salir— y comprueba lo que importa: que el acceso es un JWT y el refresco un token opaco del que
 * solo queda el hash, que el perfil no lleva el hash, que un token vencido o con la firma cambiada
 * da 401 y que cerrar dos veces no es un error.</p>
 *
 * <p><strong>Lo que cambió con la decisión 192 y por qué estas pruebas lo dicen así:</strong></p>
 * <ul>
 *   <li>El token de acceso es un JWT: no se guarda en la base y lo valida Spring Security.</li>
 *   <li>«Cerrar sesión» revoca el <em>refresco</em>; el acceso sigue sirviendo hasta que vence
 *       (≤15 min). Es la consecuencia que el dueño aceptó y que docs/70 §1 y §9 documentan. Por eso
 *       las pruebas de cierre afirman lo que de verdad pasa: la fila queda revocada y el JWT sigue
 *       aceptándose dentro de su ventana. Las pruebas de 401 usan un JWT vencido o manipulado, que
 *       es el rechazo real.</li>
 *   <li>Una ruta pública se resuelve aunque llegue un Bearer viejo (hallazgo de la revisión de 6d):
 *       se prueba con un JWT <strong>vencido</strong>, que antes no existía.</li>
 * </ul>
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

    /** 12 horas y 30 días, en segundos: las dos vigencias del REFRESCO (docs/55 §2.2). */
    private static final long DOCE_HORAS = 43_200L;
    private static final long TREINTA_DIAS = 2_592_000L;

    /** 15 minutos, en segundos: la vigencia del ACCESO en producción (docs/70 §2). */
    private static final long QUINCE_MINUTOS = 900L;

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
        registro.add("rutaluvianos.jwt.clave-privada", ClavesDeJwtDePrueba::pem);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    /** El mismo emisor de la aplicación: sirve para fabricar el JWT vencido de las pruebas. */
    @Autowired
    private JwtEncoder codificador;

    @Autowired
    private com.nimbusds.jose.jwk.JWKSet clavesPublicas;

    @Value("${rutaluvianos.jwt.emisor}")
    private String emisor;

    @Value("${rutaluvianos.jwt.acceso-ttl}")
    private Duration vigenciaDelAcceso;

    @BeforeEach
    void baseLimpia() {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
    }

    // ------------------------------------------------------------------
    // POST /v1/sesiones
    // ------------------------------------------------------------------

    @Test
    @DisplayName("login correcto: 200 con JWT de acceso y, en la base, solo el SHA-256 del refresco")
    void loginCorrectoGuardaSoloElHash() throws Exception {
        registrarYActivar();

        MvcResult respuesta = iniciar(CORREO, CONTRASENA, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.puedeComprar").value(true))
                .andExpect(jsonPath("$.puedeVender").value(false))
                .andExpect(jsonPath("$.motivoSuspension").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.tokenDeRefresco").isNotEmpty())
                .andExpect(jsonPath("$.expiraRefresco").isNotEmpty())
                .andReturn();

        String acceso = valorDe(respuesta);
        String refresco = campo(respuesta, "tokenDeRefresco");
        String guardado = jdbc.queryForObject(
                "SELECT token_hash FROM identidad.sesion", String.class);

        assertAll(
                () -> assertEquals(3, acceso.split("\\.").length,
                        "el acceso es un JWT: cabecera, cuerpo y firma"),
                () -> assertTrue(acceso.startsWith("eyJ"),
                        "la cabecera va en base64url JSON: empieza por eyJ"),
                () -> assertTrue(refresco.matches("[A-Za-z0-9_-]{43}"),
                        "el refresco son 32 bytes en base64url sin relleno"),
                () -> assertNotEquals(refresco, guardado, "el refresco no puede quedar en claro"),
                () -> assertEquals(huella(refresco), guardado, "en la base va su SHA-256"),
                () -> assertEquals(64, guardado.length(), "SHA-256 en hexadecimal son 64"),
                () -> assertEquals(0, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion WHERE token_hash = ?",
                        Integer.class, refresco), "el refresco en claro no está en la base"),
                () -> assertEquals(0, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion WHERE token_hash = ?",
                        Integer.class, acceso), "el JWT de acceso no se guarda en ninguna tabla"),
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
    @DisplayName("recordarme: 30 días de refresco con él y 12 horas sin él; el acceso siempre 15 min")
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
                        "la base tiene que guardar 12 h y 30 días exactos de refresco"),
                () -> assertTrue(entre(expiraDe(normal, "expiraRefresco"),
                        ahora.plusSeconds(DOCE_HORAS - 300),
                        ahora.plusSeconds(DOCE_HORAS + 300)),
                        "expiraRefresco normal debe caer a 12 h de ahora"),
                () -> assertTrue(expiraDe(recordada, "expiraRefresco")
                        .isAfter(ahora.plusSeconds(TREINTA_DIAS - 300)),
                        "expiraRefresco con recordarme debe caer a 30 días de ahora"),
                () -> assertTrue(entre(expiraDe(normal, "expiraEn"),
                        ahora.plusSeconds(QUINCE_MINUTOS - 120),
                        ahora.plusSeconds(QUINCE_MINUTOS + 120)),
                        "el acceso vence en 15 min: es lo que se pidió para producción"),
                () -> assertEquals(vigenciaDelAcceso.toSeconds(), QUINCE_MINUTOS,
                        "el perfil por defecto no puede alargar el acceso"),
                () -> assertTrue(Duration.between(expiraDe(normal, "expiraEn"),
                        expiraDe(recordada, "expiraEn")).abs().toSeconds() <= 5,
                        "recordarme no alarga el token de acceso"),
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
    @DisplayName("perfil sin token, con basura, vencido o con la firma cambiada: los cuatro son 401; el preflight pasa")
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

        // Vencido de verdad: se firma con el mismo emisor, pero con exp en el pasado.
        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtVencido()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));

        // Firma manipulada: un carácter cambiado en el tercer tramo.
        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + conLaFirmaCambiada(entrar())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));

        // Cerrar la sesión revoca el refresco Y mata el acceso en el acto (decisión 194): el mismo
        // JWT que acaba de cerrar ya no sirve, no hay que esperar a que venza.
        String accesoTrasCerrar = entrar();
        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accesoTrasCerrar))
                .andExpect(status().isNoContent());
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NOT NULL",
                Integer.class), "el cierre tiene que dejar la sesión revocada");

        // El resource server no puede romper el OPTIONS del preflight (docs/70 §4, CORS dentro).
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
    @DisplayName("cerrar sesión: 204, revoca el refresco y el acceso da 401 en el acto (decisión 194)")
    void cerrarSesionRevocaElRefresco() throws Exception {
        registrarYActivar();
        MvcResult respuesta = iniciar(CORREO, CONTRASENA, false)
                .andExpect(status().isOk()).andReturn();
        String acceso = campo(respuesta, "token");
        String refresco = campo(respuesta, "tokenDeRefresco");

        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isNoContent());

        assertNotNull(jdbc.queryForObject(
                "SELECT revocada_en FROM identidad.sesion WHERE token_hash = ?",
                java.sql.Timestamp.class, huella(refresco)),
                "el cierre tiene que dejar fecha de revocación en la fila del refresco");

        // El refresco ya no sirve: la fila queda revocada (no borrada). La rotación con 401 y la
        // detección de reuso viven en RefrescoApiTest (7b-2); aquí se comprueba además que el
        // ACCESO muere en el acto por la lista negra (decisión 194).
        assertAll(
                () -> assertEquals(1, jdbc.queryForObject("""
                        SELECT count(*) FROM identidad.sesion
                        WHERE token_hash = ? AND revocada_en IS NOT NULL
                        """, Integer.class, huella(refresco)),
                        "la fila del refresco queda revocada, no borrada"),
                () -> assertEquals(0, jdbc.queryForObject("""
                        SELECT count(*) FROM identidad.sesion
                        WHERE token_hash = ? AND revocada_en IS NULL
                        """, Integer.class, huella(refresco)),
                        "el refresco no puede seguir vigente"));

        // Y el acceso ya no vale: el cierre lo metió en la lista negra, sin esperar a sus 15 min.
        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));
    }

    @Test
    @DisplayName("cerrar dos veces: 204 las dos veces, no es un error (idempotente, docs/59 §3.6)")
    void cerrarDosVecesNoEsUnError() throws Exception {
        registrarYActivar();
        String valor = entrar();

        for (int cierre = 1; cierre <= 2; cierre++) {
            mvc.perform(delete("/v1/sesiones/actual")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + valor))
                    .andExpect(status().isNoContent());
        }

        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NOT NULL",
                Integer.class), "solo una fila revocada");
    }

    @Test
    @DisplayName("el esquema del Bearer no distingue mayúsculas: «bearer» también revoca (H1)")
    void cerrarConBearerEnMinusculasTambienRevoca() throws Exception {
        registrarYActivar();
        String valor = entrar();

        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "bearer " + valor))
                .andExpect(status().isNoContent());

        // La fila de `sesion` guarda el hash del REFRESCO, no el del acceso (que es un JWT y no se
        // guarda): se comprueba que quedó revocada, no por hash.
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NOT NULL", Integer.class),
                "un «bearer» en minúsculas tiene que cerrar la sesión");

        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + valor))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("cerrar con un token de firma falsa es 204 pero NO revoca nada (H2)")
    void cerrarConFirmaFalsaNoRevocaNinguna() throws Exception {
        registrarYActivar();
        String valor = entrar();
        int revocadasAntes = jdbc.queryForObject(
                "SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NOT NULL", Integer.class);

        // Mismo token con la firma cambiada: la estructura es válida, la firma no.
        int firma = valor.lastIndexOf('.') + 1;
        char primero = valor.charAt(firma);
        // Se cambia UN carácter de la firma: el token sigue teniendo la forma correcta (3 partes,
        // firma de 43 caracteres) y lo único que falla es la verificación de la firma.
        String firmaMala = valor.substring(0, firma) + (primero == 'A' ? 'B' : 'A') + valor.substring(firma + 1);
        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + firmaMala))
                .andExpect(status().isNoContent());

        assertEquals(revocadasAntes, jdbc.queryForObject(
                "SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NOT NULL", Integer.class),
                "una firma falsa no puede cerrar la sesión de nadie");
        // Y el token bueno sigue sirviendo: no se tocó.
        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + valor))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("cerrar con la fila del refresco ya vencida es 204 y revoca el acceso (H4)")
    void cerrarConRefrescoVencidoEs204YRevoca() throws Exception {
        registrarYActivar();
        MvcResult inicio = iniciar(CORREO, CONTRASENA, false).andExpect(status().isOk()).andReturn();
        String acceso = valorDe(inicio);
        String refresco = campo(inicio, "tokenDeRefresco");

        // Se envejece la fila del REFRESCO (la de `sesion` guarda su hash, no el del acceso) y se
        // mueve también `creado_en`: si no, la fila sería imposible y saldría SesionInvalida (401)
        // en vez de SesionVencida. Se comprueba que el UPDATE tocó 1 fila, o la prueba no probaría nada.
        assertEquals(1, jdbc.update("""
                UPDATE identidad.sesion
                   SET creado_en = now() - interval '13 hours',
                       expira_en = now() - interval '1 hour'
                 WHERE token_hash = ?""", huella(refresco)), "el vencimiento tiene que haber tocado la fila del refresco");

        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isNoContent());

        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("cerrar sin token también es 204: no hay nada que cerrar y no se filtra nada")
    void cerrarSinTokenEs204() throws Exception {
        mvc.perform(delete("/v1/sesiones/actual"))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer no-es-un-token"))
                .andExpect(status().isNoContent());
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
    @DisplayName("un JWT vencido en la cabecera no impide volver a entrar")
    void tokenVencidoNoImpideEntrar() throws Exception {
        registrarYActivar();
        String vencido = jwtVencido();

        // El cliente que guardó el token y lo manda en todas las llamadas debe poder re-entrar.
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("correo", CORREO);
        cuerpo.put("contrasena", CONTRASENA);
        cuerpo.put("recordarme", false);
        cuerpo.put("dispositivo", DISPOSITIVO);
        mvc.perform(post("/v1/sesiones")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + vencido)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(cuerpo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    @DisplayName("un JWT vencido no impide pedir un código (ruta pública)")
    void tokenVencidoNoImpidePedirCodigo() throws Exception {
        registrarYActivar();

        mvc.perform(post("/v1/codigos")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtVencido())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificador\":\"" + CORREO + "\",\"tipo\":\"VERIFICAR_CORREO\"}"))
                .andExpect(status().isAccepted());
    }

    @Test
    @DisplayName("la ruta que exige sesión sigue rechazando el JWT vencido")
    void rutaProtegidaSigueRechazandoElTokenVencido() throws Exception {
        registrarYActivar();

        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtVencido()))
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
        String refresco = "refresco-de-prueba-que-no-debe-salir";
        SesionRespuesta sesion = new SesionRespuesta(credencial,
                Instant.parse("2026-12-06T10:15:00Z"),
                refresco,
                Instant.parse("2026-12-06T22:00:00Z"),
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
                () -> assertFalse(sesion.toString().contains(refresco),
                        "el refresco tampoco se imprime"),
                () -> assertTrue(sesion.toString().contains("tokens ocultos")),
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

    private Instant expiraDe(MvcResult respuesta, String nombreDelCampo) throws Exception {
        JsonNode cuerpo = json.readTree(respuesta.getResponse().getContentAsByteArray());
        return Instant.parse(cuerpo.get(nombreDelCampo).asText());
    }

    /**
     * Un JWT firmado por nosotros con {@code exp} en el pasado.
     *
     * <p>Se fabrica en la prueba porque el token de acceso ya no se puede «vencer» tocando la base:
     * no está en la base. Lo que se vence es el claim {@code exp}, y lo comprueba el resource server
     * con su tolerancia de reloj de 60 s, así que se retrocede diez minutos.</p>
     */
    private String jwtVencido() {
        Instant caducado = Instant.now().minus(Duration.ofMinutes(10));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(emisor)
                .subject(UsuarioId.generar().valor().toString())
                .claim("sid", SesionId.generar().valor().toString())
                .claim("est", "ACTIVO")
                .claim("rol", List.of())
                .issuedAt(caducado.minus(vigenciaDelAcceso))
                .expiresAt(caducado)
                .build();
        return codificador
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).type("JWT")
                                .keyId(clavesPublicas.getKeys().getFirst().getKeyID()).build(), claims))
                .getTokenValue();
    }

    /**
     * El mismo token con un carácter cambiado <strong>en medio</strong> de la firma.
     *
     * <p>No vale tocar el último carácter: en base64url el último tramo de una firma de 32 bytes solo
     * lleva 2 bits útiles, así que cambiar la letra final puede decodificar a los mismos bytes y la
     * firma seguiría siendo válida. Se cambia un carácter del centro, donde los 6 bits cuentan.</p>
     */
    private static String conLaFirmaCambiada(String token) {
        String[] partes = token.split("\\.");
        String firma = partes[2];
        int posicion = firma.length() / 2;
        char cambiado = firma.charAt(posicion) == 'A' ? 'B' : 'A';
        partes[2] = firma.substring(0, posicion) + cambiado + firma.substring(posicion + 1);
        return String.join(".", partes);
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
