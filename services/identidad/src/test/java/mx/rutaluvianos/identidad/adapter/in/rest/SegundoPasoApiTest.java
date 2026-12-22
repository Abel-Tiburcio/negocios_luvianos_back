package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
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

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import mx.rutaluvianos.identidad.AplicacionIdentidad;
import mx.rutaluvianos.identidad.application.dto.CanalEnvio;
import mx.rutaluvianos.identidad.application.port.salida.AvisadorDeSeguridad;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigosDeRecuperacion;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.domain.modelo.CodigoDeRecuperacion;
import mx.rutaluvianos.identidad.domain.valor.CodigoDeRecuperacionId;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.politica.PoliticaDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.politica.Totp;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Cambio S — segundo paso del personal de plataforma (docs/83 §3, casos S1 a S24; decisiones 64, 135,
 * 230, 231, 235 y 256), por HTTP contra el contexto completo, Flyway y un PostgreSQL 16 real.
 *
 * <p>Cada prueba se escribió desde la columna «Entonces» de docs/83, no desde el código. Las que
 * cubren casos de abuso llevan {@code [abuso]} en el nombre. Si Docker no responde la clase se salta y
 * el script la reporta como NO verificada.</p>
 *
 * <p>El correo no sale a ningún lado: {@link CapturaDeEnvios} guarda lo que se habría enviado para que
 * la prueba use el código que el servicio generó de verdad.</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@Import(SegundoPasoApiTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class SegundoPasoApiTest {

    private static final String CONTRASENA = "una frase muy larga 2026";
    private static final String ADMIN = "admin@plataforma.com";
    private static final UUID NEGOCIO = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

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

    @TestConfiguration
    static class ConfiguracionDePrueba {

        @Bean
        @Primary
        CapturaDeEnvios capturaDeEnvios() {
            return new CapturaDeEnvios();
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private CapturaDeEnvios envios;
    @Autowired
    private EmisorDeTokens emisor;
    @Autowired
    private RepositorioRoles repositorioRoles;
    @Autowired
    private PoliticaDelSegundoPaso politica;
    @Autowired
    private RepositorioCodigosDeRecuperacion repositorioDeRecuperacion;

    private ListAppender<ILoggingEvent> registros;
    private int telefonos;

    @BeforeEach
    void baseLimpia() {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
        // `auditoria` es inmutable (V5): no se trunca; cada prueba mira solo las filas de su propia persona.
        envios.limpiar();
        telefonos = 0;
        registros = new ListAppender<>();
        registros.start();
        ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).addAppender(registros);
    }

    @AfterEach
    void quitarCapturaDeRegistros() {
        ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).detachAppender(registros);
        jdbc.execute("DROP TRIGGER IF EXISTS falla_auditoria ON identidad.auditoria");
    }

    // ------------------------------------------------------------------
    // Quién lo exige (S1, S2)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S1: admin, operador, soporte y cobranza con la contraseña correcta NO reciben el acceso")
    void s1_elPersonalDePlataformaNoRecibeElAcceso() throws Exception {
        for (String rol : List.of("admin", "operador", "soporte", "cobranza")) {
            String correo = "%s@plataforma.com".formatted(rol);
            UUID id = sembrarConRol(correo, rol, null);

            JsonNode respuesta = login(correo).andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString().transform(this::leer);

            assertAll(rol,
                    () -> assertTrue(respuesta.get("requiereSegundoPaso").asBoolean()),
                    () -> assertNull(respuesta.get("tokenDeRefresco"), "sin refresco"),
                    () -> assertNull(respuesta.get("token"), "sin acceso completo"),
                    () -> assertNotNull(respuesta.get("tokenIntermedio")),
                    () -> assertEquals(0, jdbc.queryForObject(
                            "SELECT count(*) FROM identidad.sesion WHERE usuario_id = ?", Integer.class, id),
                            "no se abre ninguna sesión"));
        }
    }

    @Test
    @DisplayName("S2: cliente, dueño, encargado, empleado y repartidor entran sin segundo paso y sin amr")
    void s2_losDemasRolesNoCambian() throws Exception {
        sembrarPersona("cliente@x.com");
        for (String rol : List.of("dueno", "encargado", "empleado")) {
            sembrarConRol("%s@x.com".formatted(rol), rol, NEGOCIO);
        }
        sembrarConRol("repartidor@x.com", "repartidor", null);

        for (String correo : List.of("cliente@x.com", "dueno@x.com", "encargado@x.com", "empleado@x.com",
                "repartidor@x.com")) {
            JsonNode respuesta = leer(login(correo).andExpect(status().isOk()).andReturn());
            assertAll(correo,
                    () -> assertNotNull(respuesta.get("token")),
                    () -> assertNotNull(respuesta.get("tokenDeRefresco")),
                    () -> assertNull(respuesta.get("requiereSegundoPaso")),
                    () -> assertNull(claimsDe(respuesta.get("token").asText()).get("amr"),
                            "sin segundo paso no hay marca amr"));
        }
    }

    // ------------------------------------------------------------------
    // El acceso intermedio (S3, S4)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S3 [abuso]: el acceso intermedio no sirve para nada más que completar el paso")
    void s3_elAccesoIntermedioNoSirveParaNadaMas() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode claims = claimsDe(intermedio);
        assertAll("el token intermedio no es una sesión",
                () -> assertNull(claims.get("sid")),
                () -> assertNull(claims.get("rol")),
                () -> assertNull(claims.get("est")),
                () -> assertNull(claims.get("amr")),
                () -> assertEquals("segundo-paso", claims.get("prp").asText()));

        for (String ruta : List.of("/v1/usuarios/yo", "/v1/usuarios/yo/roles", "/v1/admin/prueba")) {
            mvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/v1/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"a@b.com\",\"rol\":\"admin\"}"))
                .andExpect(status().isUnauthorized());
        // Tampoco es un refresco.
        mvc.perform(post("/v1/sesiones/refrescar").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("tokenDeRefresco", intermedio))))
                .andExpect(status().is4xxClientError());
        // Y no abre ninguna sesión por sí solo.
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.sesion", Integer.class));
    }

    @Test
    @DisplayName("S3 [abuso]: un acceso completo (de un cliente) no sirve en las rutas del segundo paso")
    void s3_unAccesoCompletoNoSirveEnElSegundoPaso() throws Exception {
        sembrarPersona("cliente@x.com");
        String completo = leer(login("cliente@x.com").andReturn()).get("token").asText();
        mvc.perform(post("/v1/sesiones/segundo-paso/app").header(HttpHeaders.AUTHORIZATION, "Bearer " + completo))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/v1/sesiones/segundo-paso/verificacion")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + completo)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"codigo\":\"123456\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/v1/sesiones/segundo-paso/app")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("S4: sin segundo paso configurado solo puede configurarlo (y no completar nada sin configurar)")
    void s4_laPrimeraVezSoloPuedeConfigurar() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        JsonNode desafio = leer(login(ADMIN).andExpect(status().isOk()).andReturn());
        assertAll(
                () -> assertEquals("CONFIGURAR", desafio.get("estado").asText()),
                () -> assertTrue(desafio.get("metodo").isNull() || desafio.get("metodo") == null));

        String intermedio = desafio.get("tokenIntermedio").asText();
        mvc.perform(post("/v1/sesiones/segundo-paso/verificacion")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"codigo\":\"123456\"}"))
                .andExpect(status().isConflict());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.sesion", Integer.class));
    }

    // ------------------------------------------------------------------
    // Configurar la app (S5, S6, S7, S14)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S5: activar la app entrega un secreto y 8 códigos de recuperación, una sola vez")
    void s5_secretoYOchoCodigosUnaSolaVez() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);

        JsonNode configuracion = configurarApp(intermedio);
        List<String> codigos = codigosDe(configuracion);

        assertAll(
                () -> assertTrue(configuracion.get("secreto").asText().matches("[A-Z2-7]{32}"),
                        "secreto de 20 bytes en Base32"),
                () -> assertTrue(configuracion.get("enlace").asText().startsWith("otpauth://totp/")),
                () -> assertTrue(configuracion.get("enlace").asText().contains(configuracion.get("secreto").asText())),
                () -> assertEquals(8, codigos.size()),
                () -> assertEquals(8, new HashSet<>(codigos).size(), "todos distintos"),
                () -> assertTrue(codigos.stream().allMatch(c -> c.matches("[A-Z2-9]{5}-[A-Z2-9]{5}"))));

        // «Una sola vez»: ninguna otra respuesta repite el secreto ni los códigos.
        String despues = login(ADMIN).andReturn().getResponse().getContentAsString();
        assertFalse(despues.contains(configuracion.get("secreto").asText()));
        codigos.forEach(c -> assertFalse(despues.contains(c)));
    }

    @Test
    @DisplayName("S5: configurar otra vez mientras sigue PENDIENTE reemplaza el secreto y los códigos")
    void s5_reconfigurarPendienteReemplaza() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        JsonNode primera = configurarApp(intermedio(ADMIN));
        JsonNode segunda = configurarApp(intermedio(ADMIN));

        assertNotEquals(primera.get("secreto").asText(), segunda.get("secreto").asText());
        assertEquals(8, jdbc.queryForObject("SELECT count(*) FROM identidad.codigo_recuperacion WHERE usuario_id = ?",
                Integer.class, id), "los 8 viejos se sustituyeron, no se sumaron");
        // El secreto viejo ya no activa.
        mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigo", codigoDeApp(primera, 0))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("S6: el secreto TOTP está CIFRADO en la base, no en claro")
    void s6_elSecretoEstaCifradoEnLaBase() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        JsonNode configuracion = configurarApp(intermedio(ADMIN));
        String secreto = configuracion.get("secreto").asText();

        String guardado = jdbc.queryForObject("SELECT secreto_cifrado FROM identidad.segundo_paso WHERE usuario_id = ?",
                String.class, id);
        byte[] crudo = base32(secreto);
        assertAll(
                () -> assertTrue(guardado.startsWith("v1."), "formato de la versión de cifrado"),
                () -> assertFalse(guardado.contains(secreto), "no está el Base32"),
                () -> assertFalse(guardado.contains(Base64.getEncoder().encodeToString(crudo)), "ni el Base64"),
                () -> assertFalse(guardado.contains(new String(crudo, StandardCharsets.ISO_8859_1)), "ni los bytes"),
                () -> assertFalse(Base64.getUrlDecoder().decode(guardado.substring(3)).length < 12 + 20 + 16,
                        "IV + cifrado + etiqueta"));
        // Dos configuraciones del mismo secreto no producen el mismo texto (IV aleatorio).
        configurarApp(intermedio(ADMIN));
        assertNotEquals(guardado, jdbc.queryForObject(
                "SELECT secreto_cifrado FROM identidad.segundo_paso WHERE usuario_id = ?", String.class, id));
    }

    @Test
    @DisplayName("S7: con el código actual de la app el segundo paso queda activo y recibe su acceso")
    void s7_confirmarConElCodigoActual() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(intermedio);

        JsonNode sesion = leer(mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(configuracion, 0))))
                .andExpect(status().isOk()).andReturn());

        assertAll(
                () -> assertNotNull(sesion.get("token")),
                () -> assertNotNull(sesion.get("tokenDeRefresco")),
                () -> assertEquals("ACTIVO", jdbc.queryForObject(
                        "SELECT estado FROM identidad.segundo_paso WHERE usuario_id = ?", String.class, id)),
                () -> assertNotNull(jdbc.queryForObject(
                        "SELECT activado_en FROM identidad.segundo_paso WHERE usuario_id = ?", Object.class, id)),
                () -> assertEquals("APP", jdbc.queryForObject(
                        "SELECT segundo_paso_via FROM identidad.sesion WHERE usuario_id = ?", String.class, id)),
                () -> assertEquals(1, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion WHERE usuario_id = ?", Integer.class, id)));
        // El acceso sí sirve en la API.
        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + sesion.get("token").asText()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("S7: quien no ha activado nada, tras activar, entra en el siguiente inicio de sesión pidiendo VERIFICAR")
    void s7_despuesDeActivarElSiguienteInicioPideVerificar() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        activarApp(ADMIN);
        JsonNode desafio = leer(login(ADMIN).andReturn());
        assertEquals("VERIFICAR", desafio.get("estado").asText());
        assertEquals("app", desafio.get("metodo").asText());
    }

    @Test
    @DisplayName("S14: los 8 códigos de recuperación se guardan solo como hash")
    void s14_soloElHashDeLosCodigos() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        List<String> codigos = codigosDe(configurarApp(intermedio(ADMIN)));

        List<String> hashes = jdbc.queryForList("SELECT hash FROM identidad.codigo_recuperacion WHERE usuario_id = ?",
                String.class, id);
        assertEquals(8, hashes.size());
        for (String hash : hashes) {
            assertTrue(hash.startsWith("$argon2id$"), "Argon2id como las contraseñas");
            for (String codigo : codigos) {
                assertFalse(hash.contains(codigo));
                assertFalse(hash.contains(codigo.replace("-", "")));
            }
        }
        assertEquals(8, new HashSet<>(hashes).size(), "cada hash lleva su sal");
    }

    // ------------------------------------------------------------------
    // La ventana, la reutilización, los intentos y el bloqueo (S8 a S11)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S8: el código de hace 30 s se acepta (ventana de uno hacia atrás)")
    void s8_elCodigoAnteriorSeAcepta() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(intermedio);
        mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(configuracion, -1))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("S8: el de dentro de 30 s también (ventana de uno hacia adelante)")
    void s8_elCodigoSiguienteSeAcepta() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(intermedio);
        mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(configuracion, 1))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("S8: los de hace 60 s y de dentro de 60 s NO se aceptan y cuentan como intento")
    void s8_fueraDeLaVentanaSeRechaza() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(intermedio);
        for (int desplazamiento : new int[] {-2, 2, -3, 3}) {
            mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(configuracion, desplazamiento))))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(4, intentos(id));
    }

    @Test
    @DisplayName("S9 [abuso]: un código ya usado no se acepta otra vez dentro de su ventana")
    void s9_unCodigoUsadoNoSeReutiliza() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        JsonNode configuracion = configurarApp(intermedio(ADMIN));
        String codigo = codigoDeApp(configuracion, 0);

        mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigo", codigo))).andExpect(status().isOk());
        // Mismo código, otro inicio de sesión (el de hace un instante lo vio quien miraba por encima).
        mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigo", codigo))).andExpect(status().isBadRequest());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.sesion WHERE usuario_id = ?",
                Integer.class, id), "el segundo intento no abrió sesión");
        assertEquals(1, intentos(id), "y cuenta como intento fallido");
    }

    @Test
    @DisplayName("S10 [abuso]: un código incorrecto da el mensaje genérico de siempre y cuenta como intento")
    void s10_codigoIncorrectoGenericoYCuenta() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(intermedio);

        JsonNode malo = leer(mvc.perform(verificacion(intermedio, Map.of("codigo", incorrecto(configuracion))))
                .andExpect(status().isBadRequest()).andReturn());
        assertEquals("CODIGO_INVALIDO", malo.get("codigo").asText());
        assertEquals(1, intentos(id));

        // Es el mismo mensaje que el del flujo de códigos de siempre y que el de una recuperación mala.
        JsonNode otroMalo = leer(mvc.perform(verificacion(intermedio, Map.of("codigoDeRecuperacion", "AAAAA-BBBBB")))
                .andExpect(status().isBadRequest()).andReturn());
        assertEquals(malo.get("detail").asText(), otroMalo.get("detail").asText());
        assertEquals(malo.get("title").asText(), otroMalo.get("title").asText());
        assertEquals(2, intentos(id));
        assertFalse(malo.toString().contains("incorrecto") && malo.toString().contains("app"),
                "no dice si falló la app, la ventana o el uso");
    }

    @Test
    @DisplayName("S11 [abuso]: al llegar al límite (5) la cuenta se bloquea 15 minutos y se avisa por correo")
    void s11_cincoFallosBloqueanYAvisan() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        activarApp(ADMIN);
        JsonNode configuracion = ultimaConfiguracion;
        String intermedio = intermedio(ADMIN);

        for (int i = 1; i <= 5; i++) {
            mvc.perform(verificacion(intermedio, Map.of("codigo", incorrecto(configuracion))))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(1, envios.avisos().size(), "un solo aviso, al imponer el bloqueo");
        assertEquals(ADMIN, envios.avisos().getFirst().destino());
        assertEquals(Duration.ofMinutes(15), envios.avisos().getFirst().duracion());
        long segundos = jdbc.queryForObject("""
                SELECT extract(epoch FROM (bloqueado_hasta - now()))::bigint
                FROM identidad.segundo_paso WHERE usuario_id = ?""", Long.class, id);
        assertTrue(segundos > 14 * 60 && segundos <= 15 * 60, "15 minutos: %d s".formatted(segundos));

        // Ni el código correcto sirve mientras dura, ni se puede pedir otro acceso intermedio.
        String bueno = codigoDeApp(configuracion, 1);
        JsonNode bloqueo = leer(mvc.perform(verificacion(intermedio, Map.of("codigo", bueno)))
                .andExpect(status().isTooManyRequests()).andReturn());
        assertEquals("SEGUNDO_PASO_BLOQUEADO", bloqueo.get("codigo").asText());
        assertTrue(bloqueo.get("reintentarEnSegundos").asLong() > 0);
        login(ADMIN).andExpect(status().isTooManyRequests());

        // Pasado el bloqueo vuelve a funcionar y la cuenta empieza de cero.
        jdbc.update("UPDATE identidad.segundo_paso SET bloqueado_hasta = now() - interval '1 second' WHERE usuario_id = ?", id);
        mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigo", bueno))).andExpect(status().isOk());
        assertEquals(0, intentos(id));
    }

    @Test
    @DisplayName("S11: los intentos fallidos no se pierden aunque la petición responda error (4 no bloquean)")
    void s11_cuatroFallosNoBloquean() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        activarApp(ADMIN);
        String intermedio = intermedio(ADMIN);
        for (int i = 0; i < 4; i++) {
            mvc.perform(verificacion(intermedio, Map.of("codigo", incorrecto(ultimaConfiguracion))))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(4, intentos(id));
        assertTrue(envios.avisos().isEmpty());
        mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(ultimaConfiguracion, 1))))
                .andExpect(status().isOk());
        assertEquals(0, intentos(id), "el éxito limpia la cuenta");
    }

    // ------------------------------------------------------------------
    // Códigos de recuperación (S12, S13, S15)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S12: con un código de recuperación entra y ese código queda gastado")
    void s12_recuperacionEntraYSeGasta() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        List<String> codigos = activarApp(ADMIN);

        JsonNode sesion = leer(mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigoDeRecuperacion", codigos.getFirst())))
                .andExpect(status().isOk()).andReturn());

        assertAll(
                () -> assertNotNull(sesion.get("token")),
                () -> assertEquals("recuperacion", claimsDe(sesion.get("token").asText()).get("amr").get(2).asText()),
                () -> assertEquals(1, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.codigo_recuperacion WHERE usuario_id = ? AND usado_en IS NOT NULL",
                        Integer.class, id)),
                () -> assertEquals(7, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.codigo_recuperacion WHERE usuario_id = ? AND usado_en IS NULL",
                        Integer.class, id)));
    }

    @Test
    @DisplayName("S12: también vale escrito en minúsculas, sin guion o con espacios")
    void s12_recuperacionTolerante() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        List<String> codigos = activarApp(ADMIN);
        mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigoDeRecuperacion", " %s ".formatted(codigos.getFirst().toLowerCase().replace("-", "")))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("S13 [abuso]: un código de recuperación ya gastado se rechaza")
    void s13_recuperacionGastadaSeRechaza() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        List<String> codigos = activarApp(ADMIN);
        mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigoDeRecuperacion", codigos.getFirst()))).andExpect(status().isOk());
        mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigoDeRecuperacion", codigos.getFirst())))
                .andExpect(status().isBadRequest());
        assertEquals(7, jdbc.queryForObject(
                "SELECT count(*) FROM identidad.codigo_recuperacion WHERE usuario_id = ? AND usado_en IS NULL",
                Integer.class, id));
        assertEquals(1, intentos(id), "y cuenta como intento");
    }

    @Test
    @DisplayName("S13 [abuso]: dos peticiones a la vez con el mismo código de recuperación: solo una entra")
    void s13_dosAlaVezSoloEntraUna() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        List<String> codigos = activarApp(ADMIN);
        String a = intermedio(ADMIN);
        String b = intermedio(ADMIN);
        List<Integer> estados = new CopyOnWriteArrayList<>();
        Thread[] hilos = new Thread[2];
        for (int i = 0; i < 2; i++) {
            String token = i == 0 ? a : b;
            hilos[i] = new Thread(() -> {
                try {
                    estados.add(mvc.perform(verificacion(token, Map.of("codigoDeRecuperacion", codigos.get(1))))
                            .andReturn().getResponse().getStatus());
                } catch (Exception error) {
                    estados.add(-1);
                }
            });
            hilos[i].start();
        }
        for (Thread hilo : hilos) {
            hilo.join();
        }
        assertEquals(1, estados.stream().filter(e -> e == 200).count(), "exactamente una entra: %s".formatted(estados));
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM identidad.codigo_recuperacion WHERE usuario_id = ? AND usado_en IS NOT NULL",
                Integer.class, id));
    }

    @Test
    @DisplayName("S13 [abuso]: gastar un código es atómico en la base: de dos intentos solo uno lo consigue")
    void s13_gastarEsAtomicoEnLaBase() throws Exception {
        UUID id = sembrarPersona("atomico@plataforma.com");
        CodigoDeRecuperacion codigo = CodigoDeRecuperacion.nuevo(CodigoDeRecuperacionId.generar(),
                new UsuarioId(id), "hash", Instant.now());
        repositorioDeRecuperacion.reemplazarTodos(new UsuarioId(id), List.of(codigo));
        assertTrue(repositorioDeRecuperacion.gastar(codigo.id(), Instant.now()));
        assertFalse(repositorioDeRecuperacion.gastar(codigo.id(), Instant.now()), "la segunda no lo gasta otra vez");
        assertEquals(0, repositorioDeRecuperacion.sinGastar(new UsuarioId(id)).size());
    }

    @Test
    @DisplayName("S15: gastados los 8 no puede entrar por la web: ni vuelve a configurar con solo la contraseña")
    void s15_sinCodigosNoHayEntradaPorLaWeb() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        List<String> codigos = activarApp(ADMIN);
        for (String codigo : codigos) {
            mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigoDeRecuperacion", codigo))).andExpect(status().isOk());
        }
        // Los gastados ya no sirven (tres intentos: con 5 la cuenta se bloquearía, que es S11).
        for (String codigo : codigos.subList(0, 3)) {
            mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigoDeRecuperacion", codigo)))
                    .andExpect(status().isBadRequest());
        }
        // Con el celular perdido solo queda el comando del servidor: la web no regenera con la contraseña.
        mvc.perform(post("/v1/sesiones/segundo-paso/app").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio(ADMIN)))
                .andExpect(status().isConflict());
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio(ADMIN)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("S15 [abuso]: quien eligió el correo no tiene códigos de recuperación y no puede usarlos")
    void s15_elCorreoNoTieneRecuperacion() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio(ADMIN)))
                .andExpect(status().isAccepted());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.codigo_recuperacion WHERE usuario_id = ?",
                Integer.class, id));
        mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigoDeRecuperacion", "AAAAA-BBBBB")))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------
    // Código por correo (S16 a S19)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S16: elige el correo, recibe un código de 6 dígitos y entra al escribirlo")
    void s16_correoComoSegundoPaso() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);

        JsonNode aceptado = leer(mvc.perform(post("/v1/sesiones/segundo-paso/correo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted()).andReturn());
        assertEquals("CORREO", aceptado.get("canal").asText());
        String codigo = envios.ultimoCodigo(CanalEnvio.CORREO);
        assertTrue(codigo.matches("\\d{6}"));
        assertEquals(ADMIN, envios.ultimoDestino());

        JsonNode sesion = leer(mvc.perform(verificacion(intermedio, Map.of("codigo", codigo)))
                .andExpect(status().isOk()).andReturn());
        assertEquals("correo", claimsDe(sesion.get("token").asText()).get("amr").get(2).asText());
        assertEquals("CORREO", jdbc.queryForObject("SELECT metodo FROM identidad.segundo_paso WHERE usuario_id = ?",
                String.class, id));
        assertEquals("ACTIVO", jdbc.queryForObject("SELECT estado FROM identidad.segundo_paso WHERE usuario_id = ?",
                String.class, id));
        // En los siguientes inicios de sesión el código se manda solo.
        jdbc.update("UPDATE identidad.codigo_acceso SET creado_en = creado_en - interval '5 minutes'");
        envios.limpiar();
        JsonNode desafio = leer(login(ADMIN).andReturn());
        assertEquals("VERIFICAR", desafio.get("estado").asText());
        assertEquals("correo", desafio.get("metodo").asText());
        String segundoCodigo = envios.ultimoCodigo(CanalEnvio.CORREO);
        mvc.perform(verificacion(desafio.get("tokenIntermedio").asText(), Map.of("codigo", segundoCodigo)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("S17: el código vale 10 minutos (decisión 256; docs/83 decía 15) y es de un solo uso")
    void s17_diezMinutosYUnSoloUso() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted());
        String codigo = envios.ultimoCodigo(CanalEnvio.CORREO);

        long vigencia = jdbc.queryForObject("""
                SELECT extract(epoch FROM (expira_en - creado_en))::bigint FROM identidad.codigo_acceso
                WHERE usuario_id = ? AND tipo = 'SEGUNDO_PASO'""", Long.class, id);
        assertEquals(600, vigencia, "10 minutos, no 15");
        assertEquals(Duration.ofMinutes(10), politica.vigenciaCodigoCorreo());

        mvc.perform(verificacion(intermedio, Map.of("codigo", codigo))).andExpect(status().isOk());
        mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigo", codigo))).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("S17: pasada su vigencia el código deja de valer")
    void s17_vencidoNoVale() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted());
        String codigo = envios.ultimoCodigo(CanalEnvio.CORREO);
        jdbc.update("UPDATE identidad.codigo_acceso SET expira_en = now() - interval '1 second'");
        mvc.perform(verificacion(intermedio, Map.of("codigo", codigo))).andExpect(status().isBadRequest());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.sesion", Integer.class));
    }

    @Test
    @DisplayName("S17: un código pedido de nuevo invalida el anterior (solo vale el último)")
    void s17_elNuevoInvalidaAlAnterior() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted());
        String primero = envios.ultimoCodigo(CanalEnvio.CORREO);
        jdbc.update("UPDATE identidad.codigo_acceso SET creado_en = creado_en - interval '2 minutes'");
        mvc.perform(post("/v1/sesiones/segundo-paso/correo/reenvio").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted());
        String segundo = envios.ultimoCodigo(CanalEnvio.CORREO);
        assertNotEquals(primero, segundo);
        mvc.perform(verificacion(intermedio, Map.of("codigo", primero))).andExpect(status().isBadRequest());
        mvc.perform(verificacion(intermedio, Map.of("codigo", segundo))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("S18 [abuso]: un código pedido para otro usuario no sirve en la sesión de este")
    void s18_elCodigoEstaAtadoAQuienLoPidio() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        sembrarConRol("operador@plataforma.com", "operador", null);
        String deAdmin = intermedio(ADMIN);
        String deOperador = intermedio("operador@plataforma.com");
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + deAdmin))
                .andExpect(status().isAccepted());
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + deOperador))
                .andExpect(status().isAccepted());
        String codigoDelAdmin = envios.codigoPara(ADMIN);
        String codigoDelOperador = envios.codigoPara("operador@plataforma.com");
        assertNotEquals(codigoDelAdmin, codigoDelOperador);

        mvc.perform(verificacion(deOperador, Map.of("codigo", codigoDelAdmin))).andExpect(status().isBadRequest());
        mvc.perform(verificacion(deAdmin, Map.of("codigo", codigoDelOperador))).andExpect(status().isBadRequest());
        // Y el suyo propio sigue funcionando: el código ajeno no le gastó nada.
        mvc.perform(verificacion(deAdmin, Map.of("codigo", codigoDelAdmin))).andExpect(status().isOk());
        mvc.perform(verificacion(deOperador, Map.of("codigo", codigoDelOperador))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("S19: pedir el código otra vez antes de 60 s se rechaza por límite; después de 60 s se manda")
    void s19_sesentaSegundosEntreEnvios() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted());
        assertEquals(1, envios.correos());

        JsonNode limite = leer(mvc.perform(post("/v1/sesiones/segundo-paso/correo/reenvio")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isTooManyRequests()).andReturn());
        assertTrue(limite.get("reintentarEnSegundos").asLong() > 0 && limite.get("reintentarEnSegundos").asLong() <= 60);
        assertEquals(1, envios.correos(), "no se mandó otro correo");
        assertEquals(Duration.ofSeconds(60), politica.esperaEntreReenvios());

        jdbc.update("UPDATE identidad.codigo_acceso SET creado_en = now() - interval '61 seconds'");
        mvc.perform(post("/v1/sesiones/segundo-paso/correo/reenvio").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted());
        assertEquals(2, envios.correos());
    }

    @Test
    @DisplayName("S19 [abuso]: volver a iniciar sesión tampoco salta los 60 s")
    void s19_iniciarSesionNoSaltaElLimite() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio(ADMIN)))
                .andExpect(status().isAccepted());
        for (int i = 0; i < 4; i++) {
            login(ADMIN).andExpect(status().isOk());
        }
        assertEquals(1, envios.correos(), "un solo correo en 60 s aunque se inicie sesión varias veces");
    }

    // ------------------------------------------------------------------
    // Enumeración (S20)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S20 [abuso]: el reenvío responde igual exista o no la cuenta, y no envía nada si no existe")
    void s20_reenvioIdenticoExistaONo() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String real = intermedio(ADMIN);
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + real))
                .andExpect(status().isAccepted());
        jdbc.update("UPDATE identidad.codigo_acceso SET creado_en = now() - interval '2 minutes'");
        envios.limpiar();

        String deNadie = emisor.emitirIntermedio(UsuarioId.generar(), false, "x", Instant.now()).valor();
        MvcResult sinCuenta = mvc.perform(post("/v1/sesiones/segundo-paso/correo/reenvio")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + deNadie)).andReturn();
        assertEquals(0, envios.correos(), "a una cuenta que no existe no se le manda nada");
        MvcResult conCuenta = mvc.perform(post("/v1/sesiones/segundo-paso/correo/reenvio")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + real)).andReturn();
        assertEquals(1, envios.correos());

        assertEquals(conCuenta.getResponse().getStatus(), sinCuenta.getResponse().getStatus());
        assertEquals(conCuenta.getResponse().getContentAsString(), sinCuenta.getResponse().getContentAsString());
        assertEquals(202, sinCuenta.getResponse().getStatus());
    }

    @Test
    @DisplayName("S20 [abuso]: un código para una cuenta que no existe responde igual que un código incorrecto")
    void s20_verificacionIdenticaExistaONo() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String real = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(real);
        String deNadie = emisor.emitirIntermedio(UsuarioId.generar(), false, "x", Instant.now()).valor();

        MvcResult conCuenta = mvc.perform(verificacion(real, Map.of("codigo", incorrecto(configuracion)))).andReturn();
        MvcResult sinCuenta = mvc.perform(verificacion(deNadie, Map.of("codigo", "123456"))).andReturn();

        assertEquals(400, conCuenta.getResponse().getStatus());
        assertEquals(conCuenta.getResponse().getStatus(), sinCuenta.getResponse().getStatus());
        JsonNode a = leer(conCuenta);
        JsonNode b = leer(sinCuenta);
        for (String campo : List.of("type", "title", "status", "detail", "codigo")) {
            assertEquals(a.get(campo), b.get(campo), campo);
        }
    }

    @Test
    @DisplayName("S20: iniciar sesión con un correo inexistente y con contraseña incorrecta de un admin: misma respuesta")
    void s20_inicioDeSesionNoDelata() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        MvcResult existente = mvc.perform(post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("correo", ADMIN, "contrasena", "otra frase muy larga 1", "recordarme", false)))).andReturn();
        MvcResult inexistente = mvc.perform(post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("correo", "nadie@plataforma.com", "contrasena", "otra frase muy larga 1", "recordarme", false)))).andReturn();
        assertEquals(401, existente.getResponse().getStatus());
        JsonNode a = leer(existente);
        JsonNode b = leer(inexistente);
        assertEquals(inexistente.getResponse().getStatus(), existente.getResponse().getStatus());
        for (String campo : List.of("title", "detail", "codigo")) {
            assertEquals(a.get(campo), b.get(campo), campo);
        }
    }

    // ------------------------------------------------------------------
    // La marca amr y la autorización (S21 a S23)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S21: el acceso emitido tras el segundo paso lleva la marca amr con pwd y mfa")
    void s21_elTokenLlevaAmr() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String token = activarYEntrar(ADMIN);
        JsonNode claims = claimsDe(token);
        List<String> amr = new ArrayList<>();
        claims.get("amr").forEach(valor -> amr.add(valor.asText()));
        assertEquals(List.of("pwd", "mfa", "app"), amr);
        assertEquals("RS256", json.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[0])).get("alg").asText());
        assertNotNull(json.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[0])).get("kid"));
        assertNotNull(claims.get("sid"));
        assertEquals("admin", claims.get("rol").elements().next().asText().split(":")[0]);
    }

    @Test
    @DisplayName("S21: al refrescar la sesión el nuevo acceso conserva la marca amr")
    void s21_elRefrescoConservaLaMarca() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        activarApp(ADMIN);
        JsonNode desafio = leer(login(ADMIN).andReturn());
        JsonNode sesion = leer(mvc.perform(verificacion(desafio.get("tokenIntermedio").asText(),
                Map.of("codigo", codigoDeApp(ultimaConfiguracion, 1)))).andExpect(status().isOk()).andReturn());
        JsonNode refrescada = leer(mvc.perform(post("/v1/sesiones/refrescar").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("tokenDeRefresco", sesion.get("tokenDeRefresco").asText()))))
                .andExpect(status().isOk()).andReturn());
        assertEquals("mfa", claimsDe(refrescada.get("token").asText()).get("amr").get(1).asText());
        mvc.perform(get("/v1/admin/prueba").header(HttpHeaders.AUTHORIZATION, "Bearer " + refrescada.get("token").asText()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("S22: un acceso SIN la marca amr en una ruta de admin recibe 403; con ella, 200")
    void s22_laRutaDeAdminExigeLaMarca() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String conMarca = activarYEntrar(ADMIN);
        String sinMarca = accesoSinMarca(id);

        mvc.perform(get("/v1/admin/prueba").header(HttpHeaders.AUTHORIZATION, "Bearer " + conMarca))
                .andExpect(status().isOk());
        JsonNode problema = leer(mvc.perform(get("/v1/admin/prueba").header(HttpHeaders.AUTHORIZATION, "Bearer " + sinMarca))
                .andExpect(status().isForbidden()).andReturn());
        assertEquals("SEGUNDO_PASO_REQUERIDO", problema.get("codigo").asText());
        mvc.perform(get("/v1/admin/prueba")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("S22 [abuso]: un token con rol de plataforma pero sin amr tampoco usa las rutas compartidas")
    void s22_laReglaGlobalCubreLasRutasCompartidas() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String sinMarca = accesoSinMarca(id);
        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + sinMarca))
                .andExpect(status().isForbidden());
        mvc.perform(post("/v1/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + sinMarca)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"a@b.com\",\"rol\":\"operador\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("S22 [abuso]: un cliente sin segundo paso tampoco entra a una ruta de admin (403)")
    void s22_unClienteNoEntraAUnaRutaDeAdmin() throws Exception {
        sembrarPersona("cliente@x.com");
        String token = leer(login("cliente@x.com").andReturn()).get("token").asText();
        mvc.perform(get("/v1/admin/prueba").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("S23: quitarle el rol a un admin cierra sus sesiones en el acto (decisión 204)")
    void s23_quitarElRolCierraLasSesiones() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        UUID operador = sembrarConRol("operador@plataforma.com", "operador", null);
        String tokenAdmin = activarYEntrar(ADMIN);
        String tokenOperador = activarYEntrar("operador@plataforma.com");
        mvc.perform(get("/v1/admin/prueba").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenOperador))
                .andExpect(status().isOk());

        UUID rolId = jdbc.queryForObject("SELECT id FROM identidad.usuario_rol WHERE usuario_id = ?", UUID.class, operador);
        mvc.perform(delete("/v1/roles/{id}", rolId).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isNoContent());

        mvc.perform(get("/v1/admin/prueba").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenOperador))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenOperador))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------
    // Auditoría (S24) y registros
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S24: activar, usar recuperación, fallar y bloquear quedan en auditoría, sin datos sensibles")
    void s24_cadaPasoQuedaEnAuditoria() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(intermedio);
        List<String> recuperacion = codigosDe(configuracion);
        mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(configuracion, 0)))).andExpect(status().isOk());
        mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigoDeRecuperacion", recuperacion.getFirst()))).andExpect(status().isOk());
        String paraFallar = intermedio(ADMIN);
        for (int i = 0; i < 5; i++) {
            mvc.perform(verificacion(paraFallar, Map.of("codigo", incorrecto(configuracion)))).andExpect(status().isBadRequest());
        }
        mvc.perform(verificacion(paraFallar, Map.of("codigo", "000000"))).andExpect(status().isTooManyRequests());

        Map<String, String> resultados = new LinkedHashMap<>();
        jdbc.queryForList("SELECT accion, resultado FROM identidad.auditoria WHERE usuario_id = ? ORDER BY creado_en", id)
                .forEach(fila -> resultados.merge((String) fila.get("accion"), (String) fila.get("resultado"), (a, b) -> a.concat(",").concat(b)));
        assertAll(
                () -> assertTrue(resultados.getOrDefault("SEGUNDO_PASO_APP_INICIADA", "").contains("ok"), resultados.toString()),
                () -> assertTrue(resultados.getOrDefault("SEGUNDO_PASO_ACTIVADO", "").contains("ok")),
                () -> assertTrue(resultados.getOrDefault("SEGUNDO_PASO_RECUPERACION_USADA", "").contains("ok")),
                () -> assertEquals("negado,negado,negado,negado,negado", resultados.get("SEGUNDO_PASO_FALLIDO")),
                () -> assertEquals("negado", resultados.get("SEGUNDO_PASO_BLOQUEADO")),
                () -> assertTrue(resultados.getOrDefault("SEGUNDO_PASO_RECHAZADO", "").contains("negado"), "el intento durante el bloqueo"));

        String todo = jdbc.queryForList("SELECT concat_ws(' ', accion, entidad, datos_antes::text, datos_despues::text, user_agent) FROM identidad.auditoria WHERE usuario_id = ?",
                String.class, id).toString();
        assertFalse(todo.contains(configuracion.get("secreto").asText()));
        recuperacion.forEach(codigo -> assertFalse(todo.contains(codigo) || todo.contains(codigo.replace("-", ""))));
        assertFalse(todo.contains(paraFallar));
    }

    @Test
    @DisplayName("S24: el código por correo elegido y enviado también se audita")
    void s24_correoElegidoYReenviado() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted());
        mvc.perform(post("/v1/sesiones/segundo-paso/correo/reenvio").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isTooManyRequests());
        jdbc.update("UPDATE identidad.codigo_acceso SET creado_en = now() - interval '2 minutes'");
        mvc.perform(post("/v1/sesiones/segundo-paso/correo/reenvio").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted());
        List<String> acciones = jdbc.queryForList("SELECT accion || ':' || resultado FROM identidad.auditoria WHERE usuario_id = ? ORDER BY creado_en",
                String.class, id);
        assertTrue(acciones.contains("SEGUNDO_PASO_CORREO_ELEGIDO:ok"), acciones.toString());
        assertTrue(acciones.contains("SEGUNDO_PASO_CODIGO_ENVIADO:ok"), acciones.toString());
        assertTrue(acciones.contains("SEGUNDO_PASO_CODIGO_ENVIADO:negado"), "el reenvío rechazado por límite: %s".formatted(acciones));
    }

    @Test
    @DisplayName("S24 / decisión 254: si falla la auditoría la activación se cancela (sin sesión, sigue PENDIENTE)")
    void s24_siFallaLaAuditoriaSeCancela() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(intermedio);
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION identidad.falla_auditoria() RETURNS trigger AS $$
                BEGIN
                    IF NEW.accion = 'SEGUNDO_PASO_ACTIVADO' AND NEW.resultado = 'ok' THEN
                        RAISE EXCEPTION 'auditoría caída';
                    END IF;
                    RETURN NEW;
                END $$ LANGUAGE plpgsql""");
        jdbc.execute("CREATE TRIGGER falla_auditoria BEFORE INSERT ON identidad.auditoria FOR EACH ROW EXECUTE FUNCTION identidad.falla_auditoria()");

        MvcResult resultado = mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(configuracion, 0)))).andReturn();

        assertTrue(resultado.getResponse().getStatus() >= 500, "responde error: %d".formatted(resultado.getResponse().getStatus()));
        assertEquals("PENDIENTE", jdbc.queryForObject("SELECT estado FROM identidad.segundo_paso WHERE usuario_id = ?", String.class, id));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.sesion WHERE usuario_id = ?", Integer.class, id));
        assertFalse(resultado.getResponse().getContentAsString().contains("auditoría caída"), "no filtra el detalle");
    }

    @Test
    @DisplayName("Nada sensible en los registros: ni secreto, ni códigos, ni tokens, en todo el recorrido")
    void nadaSensibleEnLosRegistros() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(intermedio);
        List<String> recuperacion = codigosDe(configuracion);
        JsonNode sesion = leer(mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(configuracion, 0))))
                .andExpect(status().isOk()).andReturn());
        mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigo", "000001")));
        mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigoDeRecuperacion", recuperacion.getFirst()))).andExpect(status().isOk());
        for (int i = 0; i < 5; i++) {
            mvc.perform(verificacion(intermedio(ADMIN), Map.of("codigo", incorrecto(configuracion))));
        }
        sembrarConRol("operador@plataforma.com", "operador", null);
        String otro = intermedio("operador@plataforma.com");
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + otro));
        String codigoCorreo = envios.codigoPara("operador@plataforma.com");
        mvc.perform(verificacion(otro, Map.of("codigo", codigoCorreo)));

        String todo = registros.list.stream().map(ILoggingEvent::getFormattedMessage).reduce("", (a, b) -> a.concat("\n").concat(b));
        List<String> prohibidos = new ArrayList<>(recuperacion);
        prohibidos.addAll(recuperacion.stream().map(c -> c.replace("-", "")).toList());
        prohibidos.addAll(List.of(configuracion.get("secreto").asText(), intermedio, sesion.get("token").asText(),
                sesion.get("tokenDeRefresco").asText(), otro, codigoCorreo, CONTRASENA));
        for (String prohibido : prohibidos) {
            assertFalse(todo.contains(prohibido), "en los registros: %s…".formatted(prohibido.substring(0, 4)));
        }
        registros.list.stream().filter(e -> e.getThrowableProxy() != null).forEach(e -> {
            String traza = e.getThrowableProxy().getMessage();
            for (String prohibido : prohibidos) {
                assertFalse(traza != null && traza.contains(prohibido), "en una excepción registrada");
            }
        });
    }

    @Test
    @DisplayName("Los límites salen de la configuración con los valores de la decisión 256")
    void losLimitesSonConfiguracion() {
        assertAll(
                () -> assertEquals(Duration.ofMinutes(10), politica.vigenciaCodigoCorreo()),
                () -> assertEquals(5, politica.intentosMaximos()),
                () -> assertEquals(Duration.ofMinutes(15), politica.bloqueo()),
                () -> assertEquals(Duration.ofSeconds(60), politica.esperaEntreReenvios()),
                () -> assertEquals(8, politica.codigosDeRecuperacion()),
                () -> assertEquals(1, politica.ventanaTotp()),
                () -> assertEquals(Duration.ofSeconds(30), politica.pasoTotp()));
    }

    @Test
    @DisplayName("H-03 [abuso]: el endpoint público de códigos no sirve para pedir el código del segundo paso")
    void h03_elEndpointPublicoNoPideElCodigoDelSegundoPaso() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted());
        String codigo = envios.ultimoCodigo(CanalEnvio.CORREO);
        int antes = envios.correos();

        mvc.perform(post("/v1/codigos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificador\":\"%s\",\"tipo\":\"SEGUNDO_PASO\"}".formatted(ADMIN)))
                .andExpect(status().isBadRequest());

        assertEquals(antes, envios.correos(), "no se mandó otro correo");
        mvc.perform(verificacion(intermedio, Map.of("codigo", codigo))).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------
    // Correcciones de la revisión (H-01, H-02, H-04, H-06)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("H-01a [abuso]: al dar un rol de plataforma se cierran las sesiones vivas del afectado (token viejo sin amr)")
    void h01_darUnRolDePlataformaCierraLasSesionesDelAfectado() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        sembrarPersona("x@x.com");
        String viejo = leer(login("x@x.com").andExpect(status().isOk()).andReturn()).get("token").asText();
        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo)).andExpect(status().isOk());

        String tokenAdmin = activarYEntrar(ADMIN);
        mvc.perform(post("/v1/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"x@x.com\",\"rol\":\"admin\"}"))
                .andExpect(status().isCreated());

        // La sonda: con el token de antes (sin amr) ya no se puede ni asignar ni nada.
        mvc.perform(post("/v1/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"otro@x.com\",\"rol\":\"operador\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("H-01a: dar un rol que NO es de plataforma no cierra las sesiones")
    void h01_unRolDeNegocioNoCierraLasSesiones() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        sembrarPersona("x@x.com");
        String viejo = leer(login("x@x.com").andReturn()).get("token").asText();
        String tokenAdmin = activarYEntrar(ADMIN);
        mvc.perform(post("/v1/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"x@x.com\",\"rol\":\"dueno\",\"negocioId\":\"%s\"}".formatted(NEGOCIO)))
                .andExpect(status().isCreated());
        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("H-01b [abuso]: si la base dice que quien pide es de plataforma y su token no trae amr, asignar y revocar dan 403")
    void h01_denyByDefaultEnLosCasosDeUsoDeRoles() throws Exception {
        UUID x = sembrarPersona("x@x.com");
        sembrarPersona("otro@x.com");
        UUID rolOperador = sembrarConRol("operador@plataforma.com", "operador", null) == null ? null
                : jdbc.queryForObject("SELECT id FROM identidad.usuario_rol WHERE rol = 'operador'", UUID.class);
        // Token de cliente (rol:[], sin amr) y DESPUÉS el rol de admin llega por la base (sin pasar por el caso de uso).
        String viejo = leer(login("x@x.com").andReturn()).get("token").asText();
        jdbc.update("""
                INSERT INTO identidad.usuario_rol (id, usuario_id, rol, estado, desde, creado_en, actualizado_en)
                VALUES (?, ?, 'admin', 'ACTIVO', now() - interval '1 minute', now(), now())""", UUID.randomUUID(), x);

        JsonNode asignar = leer(mvc.perform(post("/v1/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"otro@x.com\",\"rol\":\"admin\"}"))
                .andExpect(status().isForbidden()).andReturn());
        assertEquals("SEGUNDO_PASO_REQUERIDO", asignar.get("codigo").asText());
        mvc.perform(delete("/v1/roles/{id}", rolOperador).header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo))
                .andExpect(status().isForbidden());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario_rol WHERE rol = 'admin' AND usuario_id <> ?",
                Integer.class, x), "no se creó ningún admin");
        assertEquals("ACTIVO", jdbc.queryForObject("SELECT estado FROM identidad.usuario_rol WHERE id = ?", String.class, rolOperador),
                "ni se revocó el rol del operador");
    }

    @Test
    @DisplayName("H-02 [abuso]: tope de 3 códigos por correo por hora (configuración), con 429")
    void h02_topePorHora() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted());
        for (int i = 0; i < 2; i++) {
            jdbc.update("UPDATE identidad.codigo_acceso SET creado_en = now() - interval '2 minutes'");
            mvc.perform(post("/v1/sesiones/segundo-paso/correo/reenvio").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                    .andExpect(status().isAccepted());
        }
        jdbc.update("UPDATE identidad.codigo_acceso SET creado_en = now() - interval '2 minutes'");
        JsonNode tope = leer(mvc.perform(post("/v1/sesiones/segundo-paso/correo/reenvio")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isTooManyRequests()).andReturn());
        assertEquals(3, envios.correos());
        assertEquals(3600, tope.get("reintentarEnSegundos").asLong());
        assertEquals(3, politica.enviosPorHora());
        // Tampoco se salta con «elegir correo» otra vez ni al iniciar sesión.
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isTooManyRequests());
        assertEquals(3, envios.correos());
    }

    @Test
    @DisplayName("H-02 [abuso]: tope de 10 códigos por correo en 24 h (configuración), con 429")
    void h02_topePorDia() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted());
        for (int i = 1; i < 10; i++) {
            jdbc.update("UPDATE identidad.codigo_acceso SET creado_en = now() - interval '2 hours'");
            mvc.perform(post("/v1/sesiones/segundo-paso/correo/reenvio").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                    .andExpect(status().isAccepted());
        }
        jdbc.update("UPDATE identidad.codigo_acceso SET creado_en = now() - interval '2 hours'");
        JsonNode tope = leer(mvc.perform(post("/v1/sesiones/segundo-paso/correo/reenvio")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isTooManyRequests()).andReturn());
        assertEquals(10, envios.correos());
        assertEquals(86400, tope.get("reintentarEnSegundos").asLong());
        assertEquals(10, politica.enviosPorDia());
    }

    @Test
    @DisplayName("H-04 [abuso]: reconfigurar estando PENDIENTE no reinicia los intentos fallidos (ni con otro método)")
    void h04_reconfigurarConservaLosIntentos() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(intermedio);
        for (int i = 0; i < 3; i++) {
            mvc.perform(verificacion(intermedio, Map.of("codigo", incorrecto(configuracion)))).andExpect(status().isBadRequest());
        }
        assertEquals(3, intentos(id));

        configurarApp(intermedio);
        assertEquals(3, intentos(id), "pedir otro secreto no pone la cuenta en cero");
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isAccepted());
        assertEquals(3, intentos(id), "cambiar de método tampoco");
    }

    @Test
    @DisplayName("H-04 [abuso]: reconfigurar no quita un bloqueo vigente")
    void h04_reconfigurarNoQuitaElBloqueo() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(intermedio);
        for (int i = 0; i < 5; i++) {
            mvc.perform(verificacion(intermedio, Map.of("codigo", incorrecto(configuracion)))).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/v1/sesiones/segundo-paso/app").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isTooManyRequests());
        mvc.perform(post("/v1/sesiones/segundo-paso/correo").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isTooManyRequests());
        assertTrue(jdbc.queryForObject("SELECT bloqueado_hasta > now() FROM identidad.segundo_paso WHERE usuario_id = ?",
                Boolean.class, id));
    }

    @Test
    @DisplayName("H-06 [abuso]: el acceso intermedio es de un solo uso: tras completar el paso no abre otra sesión")
    void h06_elIntermedioSeGastaAlCompletar() throws Exception {
        UUID id = sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(intermedio);
        mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(configuracion, 0)))).andExpect(status().isOk());

        mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(configuracion, 1)))).andExpect(status().isUnauthorized());
        mvc.perform(post("/v1/sesiones/segundo-paso/app").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isUnauthorized());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.sesion WHERE usuario_id = ?", Integer.class, id));
    }

    @Test
    @DisplayName("H-06: un intento fallido NO gasta el acceso intermedio (se puede reintentar)")
    void h06_unFalloNoGastaElIntermedio() throws Exception {
        sembrarConRol(ADMIN, "admin", null);
        String intermedio = intermedio(ADMIN);
        JsonNode configuracion = configurarApp(intermedio);
        mvc.perform(verificacion(intermedio, Map.of("codigo", incorrecto(configuracion)))).andExpect(status().isBadRequest());
        mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(configuracion, 0)))).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------
    // Ayudas
    // ------------------------------------------------------------------

    /** La última configuración de app que entregó {@link #activarApp(String)}. */
    private JsonNode ultimaConfiguracion;

    /** Configura la app y la activa con el código actual. Devuelve los códigos de recuperación. */
    private List<String> activarApp(String correo) throws Exception {
        String intermedio = intermedio(correo);
        JsonNode configuracion = configurarApp(intermedio);
        ultimaConfiguracion = configuracion;
        mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(configuracion, 0)))).andExpect(status().isOk());
        return codigosDe(configuracion);
    }

    private String activarYEntrar(String correo) throws Exception {
        String intermedio = intermedio(correo);
        JsonNode configuracion = configurarApp(intermedio);
        ultimaConfiguracion = configuracion;
        return leer(mvc.perform(verificacion(intermedio, Map.of("codigo", codigoDeApp(configuracion, 0))))
                .andExpect(status().isOk()).andReturn()).get("token").asText();
    }

    /** Un acceso completo de un admin SIN la marca (como el que habría con un rol dado después de abrir sesión). */
    private String accesoSinMarca(UUID usuarioId) {
        return emisor.emitir(SesionId.generar(), new UsuarioId(usuarioId), EstadoUsuario.ACTIVO,
                repositorioRoles.vigentesDe(new UsuarioId(usuarioId), Instant.now()), Instant.now()).valor();
    }

    private JsonNode configurarApp(String intermedio) throws Exception {
        return leer(mvc.perform(post("/v1/sesiones/segundo-paso/app")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio)).andExpect(status().isOk()).andReturn());
    }

    private static List<String> codigosDe(JsonNode configuracion) {
        List<String> codigos = new ArrayList<>();
        configuracion.get("codigosDeRecuperacion").forEach(c -> codigos.add(c.asText()));
        return codigos;
    }

    /** El código de la app para el paso actual más {@code desplazamiento} pasos de 30 s. */
    private static String codigoDeApp(JsonNode configuracion, int desplazamiento) {
        long paso = Totp.pasoDe(Instant.now(), Duration.ofSeconds(30)) + desplazamiento;
        return Totp.codigo(base32(configuracion.get("secreto").asText()), paso, 6);
    }

    /** Un código de 6 dígitos que seguro no está en la ventana (ni cerca). */
    private static String incorrecto(JsonNode configuracion) {
        Set<String> validos = new HashSet<>();
        for (int d = -4; d <= 4; d++) {
            validos.add(codigoDeApp(configuracion, d));
        }
        for (int i = 100_000; ; i += 7) {
            String candidato = Integer.toString(i);
            if (!validos.contains(candidato)) {
                return candidato;
            }
        }
    }

    private static byte[] base32(String texto) {
        byte[] salida = new byte[texto.length() * 5 / 8];
        int buffer = 0;
        int bits = 0;
        int indice = 0;
        for (char c : texto.toCharArray()) {
            buffer = (buffer << 5) | BASE32.indexOf(c);
            bits += 5;
            if (bits >= 8) {
                salida[indice++] = (byte) (buffer >> (bits - 8));
                bits -= 8;
            }
        }
        return salida;
    }

    private int intentos(UUID id) {
        return jdbc.queryForObject("SELECT intentos_fallidos FROM identidad.segundo_paso WHERE usuario_id = ?",
                Integer.class, id);
    }

    private org.springframework.test.web.servlet.RequestBuilder verificacion(String intermedio, Map<String, String> cuerpo)
            throws Exception {
        return post("/v1/sesiones/segundo-paso/verificacion")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(cuerpo));
    }

    private String intermedio(String correo) throws Exception {
        return leer(login(correo).andExpect(status().isOk()).andReturn()).get("tokenIntermedio").asText();
    }

    private ResultActions login(String correo) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", correo);
        campos.put("contrasena", CONTRASENA);
        campos.put("recordarme", false);
        campos.put("dispositivo", "Pruebas del segundo paso");
        return mvc.perform(post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)));
    }

    private UUID sembrarConRol(String correo, String rol, UUID negocio) throws Exception {
        UUID id = sembrarPersona(correo);
        jdbc.update("""
                INSERT INTO identidad.usuario_rol (id, usuario_id, negocio_id, rol, estado, desde, creado_en, actualizado_en)
                VALUES (?, ?, CAST(? AS uuid), ?, 'ACTIVO', now() - interval '1 minute', now(), now())
                """, UUID.randomUUID(), id, negocio == null ? null : negocio.toString(), rol);
        return id;
    }

    private UUID sembrarPersona(String correo) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", "Ana");
        campos.put("apellidos", "Prueba");
        campos.put("correo", correo);
        campos.put("telefono", "70000%05d".formatted(++telefonos + Math.abs(correo.hashCode() % 90_000)));
        campos.put("contrasena", CONTRASENA);
        campos.put("aceptaMarketing", false);
        mvc.perform(post("/v1/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos))).andExpect(status().isCreated());
        jdbc.update("""
                UPDATE identidad.usuario SET estado = 'ACTIVO', correo_verificado_en = now(), telefono_verificado_en = now()
                WHERE correo = CAST(? AS citext)""", correo);
        // El registro mandó su propio código de verificación: no es del segundo paso.
        envios.limpiar();
        return jdbc.queryForObject("SELECT id FROM identidad.usuario WHERE correo = CAST(? AS citext)", UUID.class, correo);
    }

    private JsonNode leer(MvcResult resultado) throws Exception {
        return json.readTree(resultado.getResponse().getContentAsByteArray());
    }

    private JsonNode leer(String texto) {
        try {
            return json.readTree(texto);
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private JsonNode claimsDe(String jwt) throws Exception {
        return json.readTree(Base64.getUrlDecoder().decode(jwt.split("\\.")[1].getBytes(StandardCharsets.UTF_8)));
    }

    /** Guarda lo que se habría enviado por correo y los avisos de seguridad, para que la prueba lo vea. */
    static final class CapturaDeEnvios implements EnviadorCodigo, AvisadorDeSeguridad {

        record Envio(String destino, String codigo) {
        }

        record Aviso(String destino, Duration duracion) {
        }

        private final List<Envio> correos = new CopyOnWriteArrayList<>();
        private final List<Aviso> avisos = new CopyOnWriteArrayList<>();

        @Override
        public void enviarPorCorreo(Correo destino, String codigo) {
            correos.add(new Envio(destino.valor(), codigo));
        }

        @Override
        public void enviarPorSms(Telefono destino, String codigo) {
            // No se usa en el segundo paso.
        }

        @Override
        public void avisarCambioDeContrasena(Correo destino) {
            // No se usa en el segundo paso.
        }

        @Override
        public void avisarBloqueoDelSegundoPaso(Correo destino, Duration duracion) {
            avisos.add(new Aviso(destino.valor(), duracion));
        }

        String ultimoCodigo(CanalEnvio canal) {
            assertEquals(CanalEnvio.CORREO, canal);
            return correos.get(correos.size() - 1).codigo();
        }

        String ultimoDestino() {
            return correos.get(correos.size() - 1).destino();
        }

        String codigoPara(String destino) {
            return correos.stream().filter(e -> e.destino().equalsIgnoreCase(destino))
                    .reduce((a, b) -> b).orElseThrow().codigo();
        }

        int correos() {
            return correos.size();
        }

        List<Aviso> avisos() {
            return avisos;
        }

        void limpiar() {
            correos.clear();
            avisos.clear();
        }
    }
}
