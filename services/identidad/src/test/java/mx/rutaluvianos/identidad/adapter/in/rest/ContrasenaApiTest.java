package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import com.fasterxml.jackson.databind.node.ObjectNode;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import mx.rutaluvianos.identidad.AplicacionIdentidad;
import mx.rutaluvianos.identidad.application.port.salida.AvisadorDeSeguridad;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Cambio P, contraseña (docs/85 §2 a §4: casos C1 a C12, W1 a W8 y T1 a T10) por HTTP contra el contexto
 * completo, Flyway y un PostgreSQL 16 real.
 *
 * <p>Cada prueba sale de la columna «Entonces» de docs/85, no del código. Las de abuso llevan
 * {@code [abuso]}. Si Docker no responde la clase se salta y se reporta como NO verificada. Ni el correo ni
 * el aviso salen a ningún lado: {@link Captura} guarda lo que se habría enviado.</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@Import(ContrasenaApiTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class ContrasenaApiTest {

    private static final String VIEJA = "una frase muy larga 2026";
    private static final String NUEVA = "otra frase distinta y larga 2027";
    private static final String CORREO = "ana@correo.com";
    private static final String ADMIN = "admin@plataforma.com";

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
        Captura captura() {
            return new Captura();
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Captura captura;
    @Autowired
    private EmisorDeTokens emisor;
    @Autowired
    private RepositorioRoles repositorioRoles;

    private ListAppender<ILoggingEvent> registros;
    private int telefonos;
    /** La auditoría es inmutable y no se vacía: cada prueba mira solo lo que ella escribió. */
    private Instant inicio;

    @BeforeEach
    void limpiarTodo() {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
        jdbc.execute("DROP TRIGGER IF EXISTS falla_auditoria ON identidad.auditoria");
        captura.limpiar();
        captura.fallarAlAvisar(false);
        telefonos = 0;
        inicio = Instant.now();
        registros = new ListAppender<>();
        registros.start();
        ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).addAppender(registros);
    }

    @AfterEach
    void quitarAppender() {
        ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).detachAppender(registros);
        jdbc.execute("DROP TRIGGER IF EXISTS falla_auditoria ON identidad.auditoria");
    }

    // ------------------------------------------------------------------
    // §2 Restablecer (C1 a C12)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("C1: con el código bueno y una contraseña nueva válida responde 204; la vieja deja de servir y la nueva entra")
    void c1_restablecer() throws Exception {
        sembrarPersona(CORREO);
        String codigo = pedirCodigo(CORREO);

        restablecer(CORREO, codigo, NUEVA).andExpect(status().isNoContent());

        login(CORREO, VIEJA).andExpect(status().isUnauthorized());
        login(CORREO, NUEVA).andExpect(status().isOk());
    }

    @Test
    @DisplayName("C2 [abuso]: el código es de un solo uso: la segunda vez es el mismo 400 y la contraseña no cambia otra vez")
    void c2_codigoDeUnSoloUso() throws Exception {
        sembrarPersona(CORREO);
        String codigo = pedirCodigo(CORREO);
        restablecer(CORREO, codigo, NUEVA).andExpect(status().isNoContent());

        restablecer(CORREO, codigo, "una tercera frase larga 2028").andExpect(status().isBadRequest())
                .andExpect(codigo("CODIGO_INVALIDO"));

        login(CORREO, NUEVA).andExpect(status().isOk());
    }

    @Test
    @DisplayName("C3 [abuso]: código equivocado, vencido o de otra cuenta: el MISMO 400 CODIGO_INVALIDO, con el mismo cuerpo, y la contraseña no cambia")
    void c3_rechazosIdenticos() throws Exception {
        sembrarPersona(CORREO);
        sembrarPersona("bea@correo.com");
        String bueno = pedirCodigo(CORREO);
        String deBea = pedirCodigo("bea@correo.com");

        MvcResult equivocado = restablecer(CORREO, "000000".equals(bueno) ? "111111" : "000000", NUEVA).andReturn();
        MvcResult deOtra = restablecer(CORREO, deBea, NUEVA).andReturn();
        jdbc.update("UPDATE identidad.codigo_acceso SET expira_en = now() - interval '1 minute'");
        MvcResult vencido = restablecer(CORREO, bueno, NUEVA).andReturn();

        for (MvcResult r : List.of(equivocado, deOtra, vencido)) {
            assertEquals(400, r.getResponse().getStatus());
            assertEquals("CODIGO_INVALIDO", leer(r).get("codigo").asText());
        }
        assertAll(
                () -> assertEquals(sinTraza(equivocado), sinTraza(deOtra)),
                () -> assertEquals(sinTraza(equivocado), sinTraza(vencido)));
        login(CORREO, VIEJA).andExpect(status().isOk());
    }

    @Test
    @DisplayName("C4 [abuso]: un correo sin cuenta da el MISMO 400 que un código malo de una cuenta real, y no deja rastro de la cuenta")
    void c4_correoSinCuenta() throws Exception {
        sembrarPersona(CORREO);
        pedirCodigo(CORREO);

        MvcResult real = restablecer(CORREO, "999999", NUEVA).andReturn();
        MvcResult sinCuenta = restablecer("no.existe@correo.com", "999999", NUEVA).andReturn();

        assertAll(
                () -> assertEquals(400, sinCuenta.getResponse().getStatus()),
                () -> assertEquals(sinTraza(real), sinTraza(sinCuenta)),
                () -> assertEquals(0, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.usuario WHERE correo = CAST('no.existe@correo.com' AS citext)",
                        Integer.class)));
    }

    @Test
    @DisplayName("C5 [abuso]: cinco códigos malos bloquean el restablecimiento: ni el código correcto sirve y la contraseña sigue igual")
    void c5_bloqueoPorIntentos() throws Exception {
        sembrarPersona(CORREO);
        String bueno = pedirCodigo(CORREO);
        String malo = "000000".equals(bueno) ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            restablecer(CORREO, malo, NUEVA).andExpect(status().isBadRequest());
        }

        restablecer(CORREO, bueno, NUEVA).andExpect(status().isTooManyRequests());

        login(CORREO, VIEJA).andExpect(status().isOk());
        login(CORREO, NUEVA).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("C6: una contraseña débil da 400 CONTRASENA_DEBIL y NO gasta el código: con una buena el mismo código sirve")
    void c6_contrasenaDebilNoGastaElCodigo() throws Exception {
        sembrarPersona(CORREO);
        String codigo = pedirCodigo(CORREO);

        restablecer(CORREO, codigo, "corta").andExpect(status().isBadRequest())
                .andExpect(codigo("CONTRASENA_DEBIL"));
        restablecer(CORREO, codigo, CORREO).andExpect(status().isBadRequest())
                .andExpect(codigo("CONTRASENA_DEBIL"));

        restablecer(CORREO, codigo, NUEVA).andExpect(status().isNoContent());
        login(CORREO, NUEVA).andExpect(status().isOk());
    }

    @Test
    @DisplayName("C7: al restablecer se cierran TODAS las sesiones: el refresco ya no sirve y el acceso viejo tampoco")
    void c7_cierraTodasLasSesiones() throws Exception {
        sembrarPersona(CORREO);
        JsonNode a = leer(login(CORREO, VIEJA).andExpect(status().isOk()).andReturn());
        JsonNode b = leer(login(CORREO, VIEJA).andExpect(status().isOk()).andReturn());
        String codigo = pedirCodigo(CORREO);

        restablecer(CORREO, codigo, NUEVA).andExpect(status().isNoContent());

        for (JsonNode sesion : List.of(a, b)) {
            refrescar(sesion.get("tokenDeRefresco").asText()).andExpect(status().isUnauthorized());
            perfil(sesion.get("token").asText()).andExpect(status().isUnauthorized());
        }
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NULL", Integer.class));
    }

    @Test
    @DisplayName("C8: manda un aviso al correo y deja auditoría RESTABLECER_CONTRASENA sin contraseña ni código")
    void c8_avisoYAuditoria() throws Exception {
        UUID id = sembrarPersona(CORREO);
        String codigo = pedirCodigo(CORREO);
        restablecer(CORREO, codigo, NUEVA).andExpect(status().isNoContent());

        Map<String, Object> fila = jdbc.queryForMap(
                """
                SELECT * FROM identidad.auditoria
                WHERE accion = 'RESTABLECER_CONTRASENA' AND resultado = 'ok' AND usuario_id = ?""", id);
        String todo = fila.toString();
        assertAll(
                () -> assertEquals(List.of(CORREO), captura.avisos()),
                () -> assertEquals(id, fila.get("usuario_id")),
                () -> assertFalse(todo.contains(NUEVA), "sin la contraseña"),
                () -> assertFalse(todo.contains(VIEJA), "ni la anterior"),
                () -> assertFalse(todo.contains(codigo), "ni el código"));
    }

    @Test
    @DisplayName("C9: una cuenta de plataforma que restablece NO recibe acceso: al volver a entrar le toca el segundo paso")
    void c9_plataformaSigueConSegundoPaso() throws Exception {
        UUID admin = sembrarPersona(ADMIN);
        darRol(admin, "admin");
        String codigo = pedirCodigo(ADMIN);

        restablecer(ADMIN, codigo, NUEVA).andExpect(status().isNoContent());

        JsonNode entrada = leer(login(ADMIN, NUEVA).andExpect(status().isOk()).andReturn());
        assertAll(
                () -> assertTrue(entrada.get("requiereSegundoPaso").asBoolean()),
                () -> assertNull(entrada.get("token"), "sin acceso completo"));
    }

    @Test
    @DisplayName("C10 [abuso]: cuentas en BAJA o BLOQUEADO reciben el mismo 400 que cualquiera y su contraseña no cambia")
    void c10_cuentasNoActivas() throws Exception {
        sembrarPersona(CORREO);
        String codigo = pedirCodigo(CORREO);
        MvcResult referencia = restablecer(CORREO, "999999", NUEVA).andReturn();
        for (String estado : List.of("BAJA", "BLOQUEADO")) {
            jdbc.update("""
                    UPDATE identidad.usuario SET estado = ?,
                           baja_en = CASE WHEN ? = 'BAJA' THEN now() END,
                           baja_motivo = CASE WHEN ? = 'BAJA' THEN 'prueba' END,
                           bloqueo_motivo = CASE WHEN ? = 'BLOQUEADO' THEN 'prueba' END""",
                    estado, estado, estado, estado);

            MvcResult r = restablecer(CORREO, codigo, NUEVA).andReturn();

            assertEquals(400, r.getResponse().getStatus(), estado);
            assertEquals(sinTraza(referencia), sinTraza(r), estado);
        }
        jdbc.update("UPDATE identidad.usuario SET estado = 'ACTIVO', bloqueo_motivo = NULL, baja_en = NULL, baja_motivo = NULL");
        assertTrue(contrasenaCoincide(CORREO, VIEJA), "la contraseña sigue siendo la vieja");
    }

    @Test
    @DisplayName("C11 [abuso]: ni la contraseña ni el código quedan en la respuesta, en la auditoría ni en los logs")
    void c11_nadaSensible() throws Exception {
        sembrarPersona(CORREO);
        String codigo = pedirCodigo(CORREO);
        MvcResult malo = restablecer(CORREO, "999999", "secretisima-frase-larga-77").andReturn();
        MvcResult bueno = restablecer(CORREO, codigo, NUEVA).andExpect(status().isNoContent()).andReturn();

        String auditoria = auditoriaDeLaPrueba();
        String logs = registros.list.stream().map(ILoggingEvent::getFormattedMessage)
                .reduce("", (x, y) -> x + "\n" + y);
        String respuestas = malo.getResponse().getContentAsString() + bueno.getResponse().getContentAsString();
        for (String secreto : List.of(NUEVA, "secretisima-frase-larga-77", codigo, VIEJA)) {
            assertFalse(auditoria.contains(secreto), "auditoría");
            assertFalse(logs.contains(secreto), "logs");
            assertFalse(respuestas.contains(secreto), "respuesta");
        }
    }

    @Test
    @DisplayName("C12: si la auditoría falla se cancela todo: la contraseña no cambia, el código sigue sin gastar y las sesiones siguen vivas")
    void c12_sinAuditoriaNoHayCambio() throws Exception {
        sembrarPersona(CORREO);
        JsonNode sesion = leer(login(CORREO, VIEJA).andExpect(status().isOk()).andReturn());
        String codigo = pedirCodigo(CORREO);
        fallarAuditoriaDe("RESTABLECER_CONTRASENA");

        restablecer(CORREO, codigo, NUEVA).andExpect(status().is5xxServerError());

        int sesionesVivas = jdbc.queryForObject(
                "SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NULL", Integer.class);
        assertAll(
                () -> assertEquals(1, sesionesVivas, "las sesiones siguen vivas"),
                () -> assertTrue(contrasenaCoincide(CORREO, VIEJA)),
                () -> assertEquals(0, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.codigo_acceso WHERE usado_en IS NOT NULL", Integer.class)),
                () -> assertTrue(captura.avisos().isEmpty(), "sin aviso de algo que no pasó"));
        perfil(sesion.get("token").asText()).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------
    // §3 Cambiar con la sesión abierta (W1 a W8)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("W1: con la actual correcta y una nueva válida responde 204 y la nueva entra")
    void w1_cambiar() throws Exception {
        sembrarPersona(CORREO);
        String token = tokenDe(CORREO);

        cambiar(token, VIEJA, NUEVA).andExpect(status().isNoContent());

        login(CORREO, NUEVA).andExpect(status().isOk());
        login(CORREO, VIEJA).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("W2 [abuso]: la actual equivocada da 403 CONTRASENA_ACTUAL_INCORRECTA con siempre el mismo mensaje, no cambia nada y tras 5 fallos se bloquea")
    void w2_actualEquivocada() throws Exception {
        sembrarPersona(CORREO);
        String token = tokenDe(CORREO);

        MvcResult primero = cambiar(token, "no es la actual 2026", NUEVA).andExpect(status().isForbidden())
                .andExpect(codigo("CONTRASENA_ACTUAL_INCORRECTA")).andReturn();
        MvcResult segundo = cambiar(token, "otra equivocada 2026", NUEVA).andReturn();
        assertEquals(sinTraza(primero), sinTraza(segundo));
        for (int i = 0; i < 3; i++) {
            cambiar(token, "sigue mal " + i + " 2026", NUEVA).andExpect(status().isForbidden());
        }

        // Quinto fallo ya contado: ni la actual correcta sirve mientras dure el bloqueo.
        cambiar(token, VIEJA, NUEVA).andExpect(status().isTooManyRequests());
        assertTrue(contrasenaCoincide(CORREO, VIEJA), "la contraseña no cambió");
    }

    @Test
    @DisplayName("W3: la nueva igual a la actual da 400 CONTRASENA_DEBIL")
    void w3_nuevaIgualActual() throws Exception {
        sembrarPersona(CORREO);

        cambiar(tokenDe(CORREO), VIEJA, VIEJA).andExpect(status().isBadRequest())
                .andExpect(codigo("CONTRASENA_DEBIL"));

        assertTrue(contrasenaCoincide(CORREO, VIEJA));
    }

    @Test
    @DisplayName("W4: cierra las OTRAS sesiones y la actual sigue viva")
    void w4_cierraLasOtras() throws Exception {
        sembrarPersona(CORREO);
        JsonNode actual = leer(login(CORREO, VIEJA).andExpect(status().isOk()).andReturn());
        JsonNode otra = leer(login(CORREO, VIEJA).andExpect(status().isOk()).andReturn());

        cambiar(actual.get("token").asText(), VIEJA, NUEVA).andExpect(status().isNoContent());

        perfil(actual.get("token").asText()).andExpect(status().isOk());
        refrescar(actual.get("tokenDeRefresco").asText()).andExpect(status().isOk());
        perfil(otra.get("token").asText()).andExpect(status().isUnauthorized());
        refrescar(otra.get("tokenDeRefresco").asText()).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("W5 [abuso]: sin acceso, con uno inventado o con uno vencido es 401 y no cambia nada")
    void w5_sinAcceso() throws Exception {
        sembrarPersona(CORREO);
        mvc.perform(put("/v1/usuarios/yo/contrasena").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoCambio(VIEJA, NUEVA))).andExpect(status().isUnauthorized());
        cambiar("inventado.inventado.inventado", VIEJA, NUEVA).andExpect(status().isUnauthorized());
        // Una sesión cerrada (acceso en lista negra) tampoco.
        JsonNode sesion = leer(login(CORREO, VIEJA).andExpect(status().isOk()).andReturn());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/v1/sesiones/actual")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + sesion.get("token").asText()));
        cambiar(sesion.get("token").asText(), VIEJA, NUEVA).andExpect(status().isUnauthorized());

        assertTrue(contrasenaCoincide(CORREO, VIEJA));
    }

    @Test
    @DisplayName("W6 [abuso]: una cuenta de plataforma SIN segundo paso en el token recibe 403 SEGUNDO_PASO_REQUERIDO y no cambia nada; con él sí")
    void w6_plataformaSinSegundoPaso() throws Exception {
        UUID admin = sembrarPersona(ADMIN);
        darRol(admin, "admin");

        cambiar(accesoSinMarca(admin), VIEJA, NUEVA).andExpect(status().isForbidden())
                .andExpect(codigo("SEGUNDO_PASO_REQUERIDO"));
        assertTrue(contrasenaCoincide(ADMIN, VIEJA));

        // Un acceso emitido ANTES de recibir el rol (sin roles en el token) tampoco sirve: manda lo que dice la base.
        String deAntesDelRol = emisor.emitir(SesionId.generar(), new UsuarioId(admin), EstadoUsuario.ACTIVO,
                List.of(), Instant.now()).valor();
        cambiar(deAntesDelRol, VIEJA, NUEVA).andExpect(status().isForbidden())
                .andExpect(codigo("SEGUNDO_PASO_REQUERIDO"));
        assertTrue(contrasenaCoincide(ADMIN, VIEJA));

        cambiar(accesoConMarca(admin), VIEJA, NUEVA).andExpect(status().isNoContent());
        assertTrue(contrasenaCoincide(ADMIN, NUEVA));
    }

    @Test
    @DisplayName("W7: avisa al correo y deja auditoría CAMBIAR_CONTRASENA sin contraseñas; un intento fallido también queda, como negado")
    void w7_avisoYAuditoria() throws Exception {
        UUID id = sembrarPersona(CORREO);
        String token = tokenDe(CORREO);
        cambiar(token, "mala 2026 mala 2026", NUEVA).andExpect(status().isForbidden());
        cambiar(token, VIEJA, NUEVA).andExpect(status().isNoContent());

        String auditoria = auditoriaDeLaPrueba();
        assertAll(
                () -> assertEquals(List.of(CORREO), captura.avisos()),
                () -> assertEquals(1, filasDeAuditoria("CAMBIAR_CONTRASENA", "resultado = 'ok'", id)),
                () -> assertEquals(1, filasDeAuditoria("CAMBIAR_CONTRASENA", "resultado <> 'ok'", id)),
                () -> assertFalse(auditoria.contains(NUEVA)),
                () -> assertFalse(auditoria.contains(VIEJA)),
                () -> assertFalse(auditoria.contains("mala 2026 mala 2026")));
    }

    @Test
    @DisplayName("W8 [abuso]: indicar a otra persona en el cuerpo o en la ruta se ignora: solo cambia la de la sesión")
    void w8_soloLaDeLaSesion() throws Exception {
        UUID ana = sembrarPersona(CORREO);
        UUID bea = sembrarPersona("bea@correo.com");
        String token = tokenDe(CORREO);
        ObjectNode cuerpo = json.createObjectNode().put("actual", VIEJA).put("nueva", NUEVA)
                .put("usuarioId", bea.toString()).put("correo", "bea@correo.com");

        mvc.perform(put("/v1/usuarios/yo/contrasena").contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content(cuerpo.toString()))
                .andExpect(status().isNoContent());
        // No hay ruta para la contraseña de otra persona.
        mvc.perform(put("/v1/usuarios/{id}/contrasena", bea).contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content(cuerpoCambio(VIEJA, NUEVA)))
                .andExpect(status().is4xxClientError());

        assertTrue(contrasenaCoincide(CORREO, NUEVA), "cambió la de la sesión (" + ana + ")");
        assertTrue(contrasenaCoincide("bea@correo.com", VIEJA), "la de la otra persona intacta");
    }

    // ------------------------------------------------------------------
    // §4 Contraseña temporal (T1 a T10)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("T2: entrar con la temporal vigente devuelve requiereCambioDeContrasena y un intermedio: sin acceso ni desafío del segundo paso")
    void t2_entradaConTemporal() throws Exception {
        UUID admin = sembrarAdminTemporal();

        JsonNode r = leer(login(ADMIN, VIEJA).andExpect(status().isOk()).andReturn());

        assertAll(
                () -> assertTrue(r.get("requiereCambioDeContrasena").asBoolean()),
                () -> assertTrue(r.hasNonNull("tokenIntermedio")),
                () -> assertNull(r.get("token")),
                () -> assertNull(r.get("tokenDeRefresco")),
                () -> assertNull(r.get("requiereSegundoPaso")),
                () -> assertEquals(0, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion WHERE usuario_id = ?", Integer.class, admin)));
    }

    @Test
    @DisplayName("T3 [abuso]: el intermedio de cambio solo sirve en su ruta: ni perfil, ni cambio con sesión, ni segundo paso")
    void t3_soloEnSuRuta() throws Exception {
        sembrarAdminTemporal();
        String intermedio = leer(login(ADMIN, VIEJA).andReturn()).get("tokenIntermedio").asText();

        for (String ruta : List.of("/v1/usuarios/yo", "/v1/usuarios/yo/roles", "/v1/admin/prueba")) {
            mvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                    .andExpect(status().isUnauthorized());
        }
        cambiar(intermedio, VIEJA, NUEVA).andExpect(status().isUnauthorized());
        mvc.perform(post("/v1/sesiones/segundo-paso/app").header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                .andExpect(status().isUnauthorized());
        assertTrue(contrasenaCoincide(ADMIN, VIEJA));
    }

    @Test
    @DisplayName("T4 [abuso]: el intermedio del segundo paso y un acceso completo NO sirven en el cambio forzoso ni aunque la cuenta tenga la temporal vigente; sin token es 401")
    void t4_otrosTokensNoSirven() throws Exception {
        UUID admin = sembrarAdminTemporal();
        // Un intermedio legítimo del segundo paso (mismo firmante, sin sid) de una cuenta CON temporal vigente:
        // lo único que lo frena es su propósito.
        String delSegundoPaso = emisor.emitirIntermedio(new UsuarioId(admin), false, "Pruebas", Instant.now()).valor();
        String completo = accesoSinMarca(admin);

        cambioForzoso(delSegundoPaso, NUEVA).andExpect(status().isUnauthorized());
        cambioForzoso(completo, NUEVA).andExpect(status().isUnauthorized());
        mvc.perform(post("/v1/sesiones/cambio-contrasena").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nueva\":\"" + NUEVA + "\"}")).andExpect(status().isUnauthorized());

        assertAll(
                () -> assertTrue(esTemporal(admin), "la temporal sigue puesta"),
                () -> assertTrue(contrasenaCoincide(ADMIN, VIEJA), "la contraseña no cambió"));
    }

    @Test
    @DisplayName("T5: la nueva igual a la temporal da 400 y la marca sigue; con una distinta responde 204, quita la marca y el intermedio no se reutiliza")
    void t5_cambioForzoso() throws Exception {
        UUID admin = sembrarAdminTemporal();
        String intermedio = leer(login(ADMIN, VIEJA).andReturn()).get("tokenIntermedio").asText();

        cambioForzoso(intermedio, VIEJA).andExpect(status().isBadRequest()).andExpect(codigo("CONTRASENA_DEBIL"));
        cambioForzoso(intermedio, "corta").andExpect(status().isBadRequest());
        assertTrue(esTemporal(admin), "sigue marcada");

        cambioForzoso(intermedio, NUEVA).andExpect(status().isNoContent());

        assertAll(
                () -> assertFalse(esTemporal(admin)),
                () -> assertNull(jdbc.queryForObject(
                        "SELECT contrasena_temporal_vence_en FROM identidad.usuario WHERE id = ?",
                        java.sql.Timestamp.class, admin)),
                () -> assertTrue(contrasenaCoincide(ADMIN, NUEVA)));
        // De un solo uso (T3 de abuso): el mismo intermedio ya no cambia nada.
        cambioForzoso(intermedio, "una frase larga y nueva 2029").andExpect(status().isUnauthorized());
        assertTrue(contrasenaCoincide(ADMIN, NUEVA));
        // Y aunque la cuenta volviera a tener una temporal vigente, el intermedio viejo ya está gastado.
        jdbc.update("""
                UPDATE identidad.usuario SET contrasena_temporal = true,
                       contrasena_temporal_vence_en = now() + interval '7 days' WHERE id = ?""", admin);
        cambioForzoso(intermedio, "una frase larga y nueva 2029").andExpect(status().isUnauthorized());
        assertTrue(esTemporal(admin), "el intermedio gastado no cambió nada");
    }

    @Test
    @DisplayName("T6: ya cambiada la temporal, entrar da el desafío del segundo paso (no el cambio) y la temporal ya no sirve")
    void t6_despuesDelCambio() throws Exception {
        UUID admin = sembrarAdminTemporal();
        String intermedio = leer(login(ADMIN, VIEJA).andReturn()).get("tokenIntermedio").asText();
        cambioForzoso(intermedio, NUEVA).andExpect(status().isNoContent());

        JsonNode entrada = leer(login(ADMIN, NUEVA).andExpect(status().isOk()).andReturn());

        assertAll(
                () -> assertTrue(entrada.get("requiereSegundoPaso").asBoolean()),
                () -> assertNull(entrada.get("requiereCambioDeContrasena")),
                () -> assertNull(entrada.get("token")));
        login(ADMIN, VIEJA).andExpect(status().isUnauthorized());
        assertEquals(admin, jdbc.queryForObject("SELECT id FROM identidad.usuario", UUID.class));
    }

    @Test
    @DisplayName("T7 [abuso]: la temporal vencida no sirve (credenciales inválidas genéricas) y la cuenta se recupera con el restablecimiento")
    void t7_temporalVencida() throws Exception {
        UUID admin = sembrarAdminTemporal();
        jdbc.update("UPDATE identidad.usuario SET contrasena_temporal_vence_en = now() - interval '1 minute' WHERE id = ?",
                admin);
        MvcResult vencida = login(ADMIN, VIEJA).andExpect(status().isUnauthorized()).andReturn();
        MvcResult equivocada = login(ADMIN, "equivocada larga 2026").andExpect(status().isUnauthorized()).andReturn();
        assertEquals(sinTraza(equivocada), sinTraza(vencida), "no delata que era la temporal");

        String codigo = pedirCodigo(ADMIN);
        restablecer(ADMIN, codigo, NUEVA).andExpect(status().isNoContent());

        assertFalse(esTemporal(admin));
        assertTrue(leer(login(ADMIN, NUEVA).andExpect(status().isOk()).andReturn())
                .get("requiereSegundoPaso").asBoolean());
    }

    @Test
    @DisplayName("T8: restablecer con la marca temporal activa funciona y la apaga")
    void t8_restablecerConMarca() throws Exception {
        UUID admin = sembrarAdminTemporal();
        String codigo = pedirCodigo(ADMIN);

        restablecer(ADMIN, codigo, NUEVA).andExpect(status().isNoContent());

        assertFalse(esTemporal(admin));
        login(ADMIN, VIEJA).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("T9: una cuenta sin la marca entra igual que siempre (acceso completo, sin cambio forzoso)")
    void t9_sinMarcaTodoIgual() throws Exception {
        sembrarPersona(CORREO);

        JsonNode r = leer(login(CORREO, VIEJA).andExpect(status().isOk()).andReturn());

        assertAll(
                () -> assertTrue(r.hasNonNull("token")),
                () -> assertNull(r.get("requiereCambioDeContrasena")));
        // Y una cuenta sin marca no puede usar el cambio forzoso ni con un intermedio legítimo de otra.
        UUID id = jdbc.queryForObject("SELECT id FROM identidad.usuario", UUID.class);
        cambioForzoso(emisor.emitirIntermedioDeCambioDeContrasena(new UsuarioId(id), Instant.now()).valor(), NUEVA)
                .andExpect(status().isUnauthorized());
        assertTrue(contrasenaCoincide(CORREO, VIEJA));
    }

    @Test
    @DisplayName("T10: entrar con la temporal y cambiarla dejan auditoría sin contraseñas ni tokens")
    void t10_auditoria() throws Exception {
        sembrarAdminTemporal();
        JsonNode r = leer(login(ADMIN, VIEJA).andReturn());
        String intermedio = r.get("tokenIntermedio").asText();
        cambioForzoso(intermedio, NUEVA).andExpect(status().isNoContent());

        String auditoria = auditoriaDeLaPrueba();
        String logs = registros.list.stream().map(ILoggingEvent::getFormattedMessage)
                .reduce("", (x, y) -> x + "\n" + y);
        assertAll(
                () -> assertEquals(1, filasDeAuditoria("CAMBIAR_CONTRASENA_TEMPORAL", "resultado = 'ok'",
                        jdbc.queryForObject("SELECT id FROM identidad.usuario", UUID.class))),
                () -> assertEquals(1, filasDeAuditoria("ENTRADA_CON_CONTRASENA_TEMPORAL", "resultado = 'ok'",
                        jdbc.queryForObject("SELECT id FROM identidad.usuario", UUID.class)),
                        "la entrada con la temporal deja su rastro"),
                () -> assertFalse(auditoria.contains(NUEVA)),
                () -> assertFalse(auditoria.contains(VIEJA)),
                () -> assertFalse(auditoria.contains(intermedio)),
                () -> assertFalse(logs.contains(NUEVA)),
                () -> assertFalse(logs.contains(intermedio)),
                () -> assertEquals(List.of(ADMIN), captura.avisos()));
    }

    @Test
    @DisplayName("T7 [abuso]: si la temporal caduca DESPUÉS de dar el intermedio, el cambio forzoso ya no sirve (401) y nada cambia")
    void t7_caducaDespuesDelIntermedio() throws Exception {
        UUID admin = sembrarAdminTemporal();
        String intermedio = leer(login(ADMIN, VIEJA).andReturn()).get("tokenIntermedio").asText();
        jdbc.update("UPDATE identidad.usuario SET contrasena_temporal_vence_en = now() - interval '1 second' WHERE id = ?",
                admin);

        cambioForzoso(intermedio, NUEVA).andExpect(status().isUnauthorized());

        assertTrue(esTemporal(admin));
        login(ADMIN, NUEVA).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("C5/H-02 [abuso]: cinco códigos malos desde cinco IP distintas agotan el código: el sexto, con el código correcto, da el mismo 400")
    void c5_codigoAgotadoDesdeVariasIp() throws Exception {
        sembrarPersona(CORREO);
        String bueno = pedirCodigo(CORREO);
        String malo = "000000".equals(bueno) ? "111111" : "000000";
        MvcResult referencia = null;
        for (int i = 0; i < 5; i++) {
            MvcResult r = restablecerDesde("203.0.113." + (i + 1), CORREO, malo, NUEVA)
                    .andExpect(status().isBadRequest()).andReturn();
            referencia = r;
        }

        MvcResult sexto = restablecerDesde("203.0.113.99", CORREO, bueno, NUEVA).andExpect(status().isBadRequest())
                .andReturn();

        assertEquals(sinTraza(referencia), sinTraza(sexto), "misma respuesta que cualquier rechazo");
        assertTrue(contrasenaCoincide(CORREO, VIEJA), "la contraseña no cambió");
    }

    @Test
    @DisplayName("C4/H-03 [abuso]: tras 5 fallos desde una IP, un correo inexistente y uno real dan lo mismo: 429 DEMASIADOS_INTENTOS")
    void c4_bloqueoIgualConOSinCuenta() throws Exception {
        sembrarPersona(CORREO);
        pedirCodigo(CORREO);
        List<String> respuestas = new java.util.ArrayList<>();
        for (String correo : List.of(CORREO, "fantasma@correo.com")) {
            for (int i = 0; i < 5; i++) {
                restablecerDesde("198.51.100.20", correo, "999999", NUEVA).andExpect(status().isBadRequest());
            }
            MvcResult r = restablecerDesde("198.51.100.20", correo, "999999", NUEVA)
                    .andExpect(status().isTooManyRequests()).andReturn();
            ObjectNode cuerpo = (ObjectNode) leer(r);
            assertEquals("DEMASIADOS_INTENTOS", cuerpo.get("codigo").asText());
            cuerpo.remove("traza");
            cuerpo.remove("reintentarEnSegundos");
            respuestas.add(cuerpo.toString());
        }
        assertEquals(respuestas.getFirst(), respuestas.getLast());
    }

    @Test
    @DisplayName("C12/H-06: si el proveedor de correo falla al avisar, igual se responde 204 y el cambio queda hecho")
    void c8_avisoCaidoNoDeshaceNada() throws Exception {
        sembrarPersona(CORREO);
        captura.fallarAlAvisar(true);
        String token = tokenDe(CORREO);
        cambiar(token, VIEJA, NUEVA).andExpect(status().isNoContent());
        assertTrue(contrasenaCoincide(CORREO, NUEVA));

        String codigo = pedirCodigo(CORREO);
        restablecer(CORREO, codigo, VIEJA).andExpect(status().isNoContent());
        assertTrue(contrasenaCoincide(CORREO, VIEJA));

        UUID admin = sembrarAdminTemporal();
        String intermedio = leer(login(ADMIN, VIEJA).andReturn()).get("tokenIntermedio").asText();
        cambioForzoso(intermedio, NUEVA).andExpect(status().isNoContent());
        assertFalse(esTemporal(admin));
    }

    @Test
    @DisplayName("T3/H-04: una sesión viva antes del cambio forzoso queda cerrada: su refresco y su acceso ya no sirven")
    void t_cambioForzosoCierraLasSesionesVivas() throws Exception {
        UUID id = sembrarPersona(CORREO);
        JsonNode viva = leer(login(CORREO, VIEJA).andExpect(status().isOk()).andReturn());
        jdbc.update("""
                UPDATE identidad.usuario SET contrasena_temporal = true,
                       contrasena_temporal_vence_en = now() + interval '7 days' WHERE id = ?""", id);
        String intermedio = leer(login(CORREO, VIEJA).andReturn()).get("tokenIntermedio").asText();

        cambioForzoso(intermedio, NUEVA).andExpect(status().isNoContent());

        refrescar(viva.get("tokenDeRefresco").asText()).andExpect(status().isUnauthorized());
        perfil(viva.get("token").asText()).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("T3/H-04 [abuso]: el intermedio de cambio dura 10 minutos: uno vencido da 401 y el que da el login trae exactamente esa vigencia")
    void t_intermedioVence() throws Exception {
        UUID admin = sembrarAdminTemporal();
        String vencido = emisor.emitirIntermedioDeCambioDeContrasena(new UsuarioId(admin),
                Instant.now().minus(Duration.ofMinutes(15))).valor();
        cambioForzoso(vencido, NUEVA).andExpect(status().isUnauthorized());
        assertTrue(esTemporal(admin));

        String vigente = leer(login(ADMIN, VIEJA).andReturn()).get("tokenIntermedio").asText();
        JsonNode claims = json.readTree(java.util.Base64.getUrlDecoder().decode(vigente.split("\\.")[1]));
        assertEquals(600, claims.get("exp").asLong() - claims.get("iat").asLong(), "10 minutos");
    }

    @Test
    @DisplayName("T3/H-04 [abuso]: con un intermedio válido, una cuenta bloqueada o dada de baja recibe 401 y nada cambia")
    void t_cuentaNoActivaConIntermedioValido() throws Exception {
        UUID admin = sembrarAdminTemporal();
        String intermedio = leer(login(ADMIN, VIEJA).andReturn()).get("tokenIntermedio").asText();
        for (String estado : List.of("BLOQUEADO", "BAJA")) {
            jdbc.update("""
                    UPDATE identidad.usuario SET estado = ?,
                           baja_en = CASE WHEN ? = 'BAJA' THEN now() END,
                           baja_motivo = CASE WHEN ? = 'BAJA' THEN 'prueba' END,
                           bloqueo_motivo = CASE WHEN ? = 'BLOQUEADO' THEN 'prueba' END WHERE id = ?""",
                    estado, estado, estado, estado, admin);

            cambioForzoso(intermedio, NUEVA).andExpect(status().isUnauthorized());
        }
        assertTrue(esTemporal(admin));
    }

    @Test
    @DisplayName("T3/C12 [abuso]: si la auditoría del cambio forzoso falla, no cambia nada y el intermedio sigue sin gastar")
    void t_auditoriaCaidaCancelaElCambioForzoso() throws Exception {
        sembrarAdminTemporal();
        String intermedio = leer(login(ADMIN, VIEJA).andReturn()).get("tokenIntermedio").asText();
        fallarAuditoriaDe("CAMBIAR_CONTRASENA_TEMPORAL");

        cambioForzoso(intermedio, NUEVA).andExpect(status().is5xxServerError());
        assertTrue(contrasenaCoincide(ADMIN, VIEJA));

        jdbc.execute("DROP TRIGGER IF EXISTS falla_auditoria ON identidad.auditoria");
        cambioForzoso(intermedio, NUEVA).andExpect(status().isNoContent());
    }

    // ------------------------------------------------------------------
    // Ayudas
    // ------------------------------------------------------------------

    private ResultActions restablecer(String correo, String codigo, String nueva) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", correo);
        campos.put("codigo", codigo);
        campos.put("nuevaContrasena", nueva);
        return mvc.perform(post("/v1/contrasena/restablecimiento").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)));
    }

    private ResultActions restablecerDesde(String ip, String correo, String codigo, String nueva) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", correo);
        campos.put("codigo", codigo);
        campos.put("nuevaContrasena", nueva);
        return mvc.perform(post("/v1/contrasena/restablecimiento").contentType(MediaType.APPLICATION_JSON)
                .with(p -> {
                    p.setRemoteAddr(ip);
                    return p;
                }).content(json.writeValueAsString(campos)));
    }

    private ResultActions cambiar(String token, String actual, String nueva) throws Exception {
        return mvc.perform(put("/v1/usuarios/yo/contrasena").contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content(cuerpoCambio(actual, nueva)));
    }

    private ResultActions cambioForzoso(String token, String nueva) throws Exception {
        return mvc.perform(post("/v1/sesiones/cambio-contrasena").contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .content(json.writeValueAsString(Map.of("nueva", nueva))));
    }

    private String cuerpoCambio(String actual, String nueva) throws Exception {
        return json.writeValueAsString(Map.of("actual", actual, "nueva", nueva));
    }

    private ResultActions login(String correo, String contrasena) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", correo);
        campos.put("contrasena", contrasena);
        campos.put("recordarme", false);
        campos.put("dispositivo", "Pruebas de contraseña");
        return mvc.perform(post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)));
    }

    private String tokenDe(String correo) throws Exception {
        return leer(login(correo, VIEJA).andExpect(status().isOk()).andReturn()).get("token").asText();
    }

    private ResultActions refrescar(String refresco) throws Exception {
        return mvc.perform(post("/v1/sesiones/refrescar").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("tokenDeRefresco", refresco))));
    }

    private ResultActions perfil(String token) throws Exception {
        return mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    /** Pide el código RECUPERAR por la API pública y devuelve el que "llegó" al correo. */
    private String pedirCodigo(String correo) throws Exception {
        captura.limpiarCodigos();
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("identificador", correo);
        campos.put("tipo", "RECUPERAR");
        mvc.perform(post("/v1/codigos").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos))).andExpect(status().isAccepted());
        return captura.ultimoCodigoPara(correo);
    }

    private org.springframework.test.web.servlet.ResultMatcher codigo(String codigo) {
        return result -> assertEquals(codigo, json.readTree(result.getResponse().getContentAsByteArray())
                .get("codigo").asText());
    }

    private JsonNode leer(MvcResult resultado) throws Exception {
        return json.readTree(resultado.getResponse().getContentAsByteArray());
    }

    /** El cuerpo de la respuesta sin la traza (que cambia en cada petición). */
    private String sinTraza(MvcResult resultado) throws Exception {
        ObjectNode nodo = (ObjectNode) leer(resultado);
        nodo.remove("traza");
        return resultado.getResponse().getStatus() + " " + nodo;
    }

    private boolean contrasenaCoincide(String correo, String contrasena) throws Exception {
        // Se prueba con el inicio de sesión real, que es lo que importa. Una temporal daría otra forma.
        return login(correo, contrasena).andReturn().getResponse().getStatus() == 200;
    }

    /** Todo lo que la auditoría guardó desde que empezó esta prueba, como un solo texto. */
    private String auditoriaDeLaPrueba() {
        return jdbc.queryForList("SELECT cast(a.* AS text) FROM identidad.auditoria a WHERE a.creado_en > ?",
                String.class, java.sql.Timestamp.from(inicio)).toString();
    }

    private int filasDeAuditoria(String accion, String condicion, UUID usuario) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM identidad.auditoria WHERE accion = ? AND usuario_id = ? AND " + condicion,
                Integer.class, accion, usuario);
    }

    private boolean esTemporal(UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT contrasena_temporal FROM identidad.usuario WHERE id = ?", Boolean.class, id));
    }

    private String accesoSinMarca(UUID usuarioId) {
        return emisor.emitir(SesionId.generar(), new UsuarioId(usuarioId), EstadoUsuario.ACTIVO,
                repositorioRoles.vigentesDe(new UsuarioId(usuarioId), Instant.now()), Instant.now()).valor();
    }

    private String accesoConMarca(UUID usuarioId) {
        return emisor.emitirConSegundoPaso(SesionId.generar(), new UsuarioId(usuarioId), EstadoUsuario.ACTIVO,
                repositorioRoles.vigentesDe(new UsuarioId(usuarioId), Instant.now()), Instant.now(),
                mx.rutaluvianos.identidad.domain.estado.ViaDelSegundoPaso.APP).valor();
    }

    private void darRol(UUID usuario, String rol) {
        jdbc.update("""
                INSERT INTO identidad.usuario_rol (id, usuario_id, negocio_id, rol, estado, desde, creado_en, actualizado_en)
                VALUES (?, ?, NULL, ?, 'ACTIVO', now() - interval '1 minute', now(), now())
                """, UUID.randomUUID(), usuario, rol);
    }

    /** Un admin como lo deja `crear-admin`: contraseña temporal vigente 7 días. */
    private UUID sembrarAdminTemporal() throws Exception {
        UUID id = sembrarPersona(ADMIN);
        darRol(id, "admin");
        jdbc.update("""
                UPDATE identidad.usuario SET contrasena_temporal = true,
                       contrasena_temporal_vence_en = now() + interval '7 days' WHERE id = ?""", id);
        return id;
    }

    private UUID sembrarPersona(String correo) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", "Ana");
        campos.put("apellidos", "Prueba");
        campos.put("correo", correo);
        campos.put("telefono", "60000%05d".formatted(++telefonos + Math.abs(correo.hashCode() % 90_000)));
        campos.put("contrasena", VIEJA);
        campos.put("aceptaMarketing", false);
        mvc.perform(post("/v1/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos))).andExpect(status().isCreated());
        jdbc.update("""
                UPDATE identidad.usuario SET estado = 'ACTIVO', correo_verificado_en = now(), telefono_verificado_en = now()
                WHERE correo = CAST(? AS citext)""", correo);
        return jdbc.queryForObject("SELECT id FROM identidad.usuario WHERE correo = CAST(? AS citext)", UUID.class,
                correo);
    }

    private void fallarAuditoriaDe(String accion) {
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION identidad.falla_auditoria() RETURNS trigger AS $$
                BEGIN
                    IF NEW.accion = '%s' AND NEW.resultado = 'ok' THEN
                        RAISE EXCEPTION 'auditoría caída';
                    END IF;
                    RETURN NEW;
                END $$ LANGUAGE plpgsql""".formatted(accion));
        jdbc.execute("DROP TRIGGER IF EXISTS falla_auditoria ON identidad.auditoria");
        jdbc.execute("""
                CREATE TRIGGER falla_auditoria BEFORE INSERT ON identidad.auditoria
                FOR EACH ROW EXECUTE FUNCTION identidad.falla_auditoria()""");
    }

    /** Guarda los códigos y los avisos que se habrían mandado por correo. */
    static final class Captura implements EnviadorCodigo, AvisadorDeSeguridad {

        private final List<String[]> codigos = new CopyOnWriteArrayList<>();
        private final List<String> avisos = new CopyOnWriteArrayList<>();

        @Override
        public void enviarPorCorreo(Correo destino, String codigo) {
            codigos.add(new String[] {destino.valor(), codigo});
        }

        @Override
        public void enviarPorSms(Telefono destino, String codigo) {
            // No se usa aquí.
        }

        @Override
        public void avisarBloqueoDelSegundoPaso(Correo destino, Duration duracion) {
            // No se usa aquí.
        }

        private volatile boolean fallar;

        void fallarAlAvisar(boolean fallar) {
            this.fallar = fallar;
        }

        @Override
        public void avisarCambioDeContrasena(Correo destino) {
            if (fallar) {
                throw new IllegalStateException("el proveedor de correo está caído");
            }
            avisos.add(destino.valor());
        }

        String ultimoCodigoPara(String correo) {
            for (int i = codigos.size() - 1; i >= 0; i--) {
                if (codigos.get(i)[0].equalsIgnoreCase(correo)) {
                    return codigos.get(i)[1];
                }
            }
            throw new AssertionError("no se envió ningún código a " + correo);
        }

        List<String> avisos() {
            return List.copyOf(avisos);
        }

        void limpiarCodigos() {
            codigos.clear();
        }

        void limpiar() {
            codigos.clear();
            avisos.clear();
        }
    }
}
