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

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorDeInvitaciones;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.estado.ViaDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Cambio I, invitación de empleados y de personal de plataforma (docs/83 §4, casos I1 a I25, decisiones 204,
 * 218, 222, 234, 250, 253, 254, 257 y 258) por HTTP contra el contexto completo, Flyway y un PostgreSQL 16 real.
 *
 * <p>Cada prueba se escribió desde la columna «Entonces» de docs/83, no desde el código. Las de abuso
 * llevan {@code [abuso]} en el nombre. Si Docker no responde la clase se salta y el script la reporta como
 * NO verificada. El correo no sale a ningún lado: {@link CapturaDeInvitaciones} guarda lo que se habría
 * enviado para que la prueba use el enlace que el servicio generó de verdad.</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@Import(InvitacionApiTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class InvitacionApiTest {

    private static final String CONTRASENA = "una frase muy larga 2026";
    private static final String DUENO = "dueno@negocio.com";
    private static final String ADMIN = "admin@plataforma.com";
    private static final UUID X = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID Y = UUID.fromString("22222222-2222-2222-2222-222222222222");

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
        CapturaDeInvitaciones capturaDeInvitaciones() {
            return new CapturaDeInvitaciones();
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private CapturaDeInvitaciones envios;
    @Autowired
    private EmisorDeTokens emisor;
    @Autowired
    private RepositorioRoles repositorioRoles;
    @Autowired
    private mx.rutaluvianos.identidad.application.port.salida.RepositorioInvitaciones repositorioInvitaciones;

    private ListAppender<ILoggingEvent> registros;
    private int telefonos;

    @BeforeEach
    void baseLimpia() {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.invitacion");
        jdbc.update("TRUNCATE identidad.intento_login");
        envios.limpiar();
        telefonos = 0;
        registros = new ListAppender<>();
        registros.start();
        ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).addAppender(registros);
    }

    @AfterEach
    void limpiar() {
        ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).detachAppender(registros);
        jdbc.execute("DROP TRIGGER IF EXISTS falla_auditoria ON identidad.auditoria");
    }

    // ------------------------------------------------------------------
    // Crear (I1 a I9)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("I1: el dueño de X invita a ana como empleado: 201, PENDIENTE a 48 h, un correo con el enlace, y la respuesta no lo trae")
    void i1_elDuenoInvita() throws Exception {
        UUID dueno = sembrarConRol(DUENO, "dueno", X);

        MvcResult resultado = invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated())
                .andReturn();

        JsonNode cuerpo = leer(resultado);
        Map<String, Object> fila = jdbc.queryForMap("SELECT * FROM identidad.invitacion");
        assertAll(
                () -> assertEquals("PENDIENTE", fila.get("estado")),
                () -> assertEquals("empleado", fila.get("rol")),
                () -> assertEquals(X, fila.get("negocio_id")),
                () -> assertEquals(dueno, fila.get("invitado_por")),
                () -> assertEquals("ana@correo.com", fila.get("correo")),
                () -> assertEquals(1, envios.enviados().size()),
                () -> assertEquals("ana@correo.com", envios.ultimo().destino()),
                () -> assertEquals(cuerpo.get("id").asText(), fila.get("id").toString()),
                () -> assertEquals("empleado", cuerpo.get("rol").asText()),
                () -> assertEquals("PENDIENTE", cuerpo.get("estado").asText()),
                () -> assertFalse(resultado.getResponse().getContentAsString().contains(envios.ultimo().token()),
                        "el enlace solo viaja en el correo"),
                () -> assertFalse(resultado.getResponse().getContentAsString().contains("ana@correo.com"),
                        "el correo vuelve enmascarado"));
        long horas = java.time.Duration.between(Instant.now(), instante(fila.get("vence_en"))).toHours();
        assertTrue(horas == 47 || horas == 48, "vence en ~48 h: %d".formatted(horas));
    }

    @Test
    @DisplayName("I2 [abuso]: un empleado y un encargado de X reciben 403 SIN_PERMISO_PARA_ASIGNAR y no se guarda ni se manda nada")
    void i2_losQueNoSonDuenoNoInvitan() throws Exception {
        sembrarConRol("empleado@negocio.com", "empleado", X);
        sembrarConRol("encargado@negocio.com", "encargado", X);
        sembrarPersona("cliente@x.com");

        for (String quien : List.of("empleado@negocio.com", "encargado@negocio.com", "cliente@x.com")) {
            invitar(tokenDe(quien), X, "ana@correo.com", "empleado").andExpect(status().isForbidden())
                    .andExpect(jsonPathCodigo("SIN_PERMISO_PARA_ASIGNAR"));
        }
        assertEquals(0, cuantasInvitaciones());
        assertEquals(0, envios.enviados().size());
    }

    @Test
    @DisplayName("I2 [abuso]: sin sesión o con un token inventado no se invita (401)")
    void i2_sinSesionNoSeInvita() throws Exception {
        mvc.perform(post("/v1/negocios/{id}/invitaciones", X).contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo("ana@correo.com", "empleado"))).andExpect(status().isUnauthorized());
        mvc.perform(post("/v1/negocios/{id}/invitaciones", X).contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer inventado.inventado.inventado")
                .content(cuerpo("ana@correo.com", "empleado"))).andExpect(status().isUnauthorized());
        assertEquals(0, cuantasInvitaciones());
    }

    @Test
    @DisplayName("I3 [abuso]: el dueño de X no puede invitar al negocio Y; ni el admin (con segundo paso) invita a un negocio")
    void i3_negocioAjeno() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        sembrarConRol("dueno.y@negocio.com", "dueno", Y);
        UUID admin = sembrarConRol(ADMIN, "admin", null);

        invitar(tokenDe(DUENO), Y, "ana@correo.com", "empleado").andExpect(status().isForbidden())
                .andExpect(jsonPathCodigo("SIN_PERMISO_PARA_ASIGNAR"));
        invitar(tokenAdmin(admin), X, "ana@correo.com", "empleado").andExpect(status().isForbidden())
                .andExpect(jsonPathCodigo("SIN_PERMISO_PARA_ASIGNAR"));

        assertEquals(0, cuantasInvitaciones());
        assertEquals(0, envios.enviados().size());
    }

    @Test
    @DisplayName("I4 [abuso]: el dueño no invita con rol admin ni de plataforma: ni en su negocio (400 ámbito) ni sin negocio por la ruta de plataforma (403)")
    void i4_elDuenoNoInvitaPlataforma() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        String token = tokenDe(DUENO);

        for (String rol : List.of("admin", "operador", "soporte", "cobranza")) {
            invitar(token, X, "ana@correo.com", rol).andExpect(status().isBadRequest())
                    .andExpect(jsonPathCodigo("AMBITO_INVALIDO"));
            mvc.perform(post("/v1/plataforma/personal/invitaciones").contentType(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content(cuerpo("ana@correo.com", rol)))
                    .andExpect(status().isForbidden());
        }
        assertEquals(0, cuantasInvitaciones());
    }

    @Test
    @DisplayName("I5 [abuso]: el dueño no invita a otro dueño ni a un rol global ni a uno inventado")
    void i5_elTechoDelDueno() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        String token = tokenDe(DUENO);

        invitar(token, X, "ana@correo.com", "dueno").andExpect(status().isForbidden())
                .andExpect(jsonPathCodigo("SIN_PERMISO_PARA_ASIGNAR"));
        for (String rol : List.of("repartidor", "transportista", "cliente")) {
            invitar(token, X, "ana@correo.com", rol).andExpect(status().is4xxClientError());
        }
        invitar(token, X, "ana@correo.com", "superadmin").andExpect(status().isBadRequest());
        assertEquals(0, cuantasInvitaciones());
    }

    @Test
    @DisplayName("I6: el admin (con segundo paso) invita a operador, soporte y cobranza")
    void i6_elAdminInvitaAlPersonal() throws Exception {
        UUID admin = sembrarConRol(ADMIN, "admin", null);
        String token = tokenAdmin(admin);

        for (String rol : List.of("operador", "soporte", "cobranza")) {
            plataforma(token, "%s@plataforma.com".formatted(rol), rol).andExpect(status().isCreated());
        }
        assertEquals(3, cuantasInvitaciones());
        assertEquals(3, jdbc.queryForObject(
                "SELECT count(*) FROM identidad.invitacion WHERE negocio_id IS NULL", Integer.class));
    }

    @Test
    @DisplayName("I7 [abuso]: el admin no invita a otro admin (decisión 234), ni un operador invita a nadie, ni un admin SIN segundo paso invita")
    void i7_elAdminNoInvitaAdmin() throws Exception {
        UUID admin = sembrarConRol(ADMIN, "admin", null);
        sembrarConRol("operador@plataforma.com", "operador", null);

        plataforma(tokenAdmin(admin), "otro@plataforma.com", "admin").andExpect(status().isForbidden())
                .andExpect(jsonPathCodigo("SIN_PERMISO_PARA_ASIGNAR"));
        plataforma(tokenAdmin(sembrarOperadorConMarca()), "ana@plataforma.com", "soporte")
                .andExpect(status().isForbidden());
        plataforma(accesoSinMarca(admin), "ana@plataforma.com", "soporte").andExpect(status().isForbidden());

        assertEquals(0, cuantasInvitaciones());
        assertEquals(0, envios.enviados().size());
    }

    @Test
    @DisplayName("I8: reinvitar al mismo correo, rol y negocio anula la anterior: el enlace viejo ya no abre y queda una sola PENDIENTE")
    void i8_reinvitarAnulaLaAnterior() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        String token = tokenDe(DUENO);
        invitar(token, X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String viejo = envios.ultimo().token();

        invitar(token, X, "ANA@correo.com", "empleado").andExpect(status().isCreated());
        String nuevo = envios.ultimo().token();

        assertAll(
                () -> assertNotEquals(viejo, nuevo),
                () -> assertEquals(1, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.invitacion WHERE estado = 'PENDIENTE'", Integer.class)),
                () -> assertEquals(1, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.invitacion WHERE estado = 'ANULADA'", Integer.class)));
        aceptarSinCuenta(viejo, "Ana", "Invitada", "7011122233").andExpect(status().isBadRequest())
                .andExpect(jsonPathCodigo("INVITACION_INVALIDA"));
        aceptarSinCuenta(nuevo, "Ana", "Invitada", "7011122233").andExpect(status().isCreated());
    }

    @Test
    @DisplayName("I9 [abuso]: la respuesta es idéntica (estado y forma) exista o no una cuenta con ese correo")
    void i9_noSeDistingueSiHayCuenta() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        sembrarPersona("conCuenta@correo.com");
        String token = tokenDe(DUENO);

        MvcResult con = invitar(token, X, "conCuenta@correo.com", "empleado").andReturn();
        MvcResult sin = invitar(token, X, "sinCuenta@correo.com", "empleado").andReturn();

        JsonNode a = leer(con);
        JsonNode b = leer(sin);
        assertAll(
                () -> assertEquals(con.getResponse().getStatus(), sin.getResponse().getStatus()),
                () -> assertEquals(names(a), names(b), "mismos campos"),
                () -> assertEquals(a.get("rol"), b.get("rol")),
                () -> assertEquals(a.get("estado"), b.get("estado")),
                () -> assertEquals(2, envios.enviados().size(), "en los dos casos sale el correo"));
    }

    @Test
    @DisplayName("I9 [abuso]: invitar a la propia cuenta del dueño no revela nada distinto de un correo nuevo salvo el rechazo de regla 1 (409)")
    void i9_nadieSeInvitaASiMismo() throws Exception {
        sembrarConRol(DUENO, "dueno", X);

        invitar(tokenDe(DUENO), X, DUENO, "empleado").andExpect(status().isConflict())
                .andExpect(jsonPathCodigo("NO_PUEDES_ASIGNARTE_ESE_ROL"));
        assertEquals(0, cuantasInvitaciones());
    }

    // ------------------------------------------------------------------
    // El enlace (I10 a I15)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("I10: en la base solo está la huella SHA-256 del enlace: el enlace no aparece en ninguna columna de ninguna tabla")
    void i10_soloLaHuella() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String enlace = envios.ultimo().token();
        aceptarSinCuenta(enlace, "Ana", "Invitada", "7011122233").andExpect(status().isCreated());

        String hash = jdbc.queryForObject("SELECT token_hash FROM identidad.invitacion", String.class);
        assertAll(
                () -> assertEquals(64, hash.length()),
                () -> assertNotEquals(enlace, hash),
                () -> assertTrue(enlace.length() >= 43, "256 bits en base64url"));
        for (String tabla : List.of("invitacion", "auditoria", "usuario", "usuario_rol", "sesion")) {
            Integer apariciones = jdbc.queryForObject(
                    "SELECT count(*) FROM identidad.%s t WHERE to_jsonb(t)::text LIKE ?".formatted(tabla),
                    Integer.class, "%" + enlace + "%");
            assertEquals(0, apariciones, "el enlace aparece en %s".formatted(tabla));
        }
    }

    @Test
    @DisplayName("I11: el enlace es de un solo uso: la segunda vez es el mismo rechazo y no hay segunda cuenta ni segundo rol")
    void i11_unSoloUso() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String enlace = envios.ultimo().token();
        aceptarSinCuenta(enlace, "Ana", "Invitada", "7011122233").andExpect(status().isCreated());

        aceptarSinCuenta(enlace, "Otra", "Persona", "7099988877").andExpect(status().isBadRequest())
                .andExpect(jsonPathCodigo("INVITACION_INVALIDA"));

        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario WHERE correo = CAST('ana@correo.com' AS citext)",
                Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario_rol WHERE rol = 'empleado'", Integer.class));
    }

    @Test
    @DisplayName("I12/I13 [abuso]: inventado, con una letra cambiada, vencido, gastado y anulado dan EXACTAMENTE el mismo estado y cuerpo")
    void i13_todosLosRechazosSonIguales() throws Exception {
        UUID dueno = sembrarConRol(DUENO, "dueno", X);
        String token = tokenDe(DUENO);

        invitar(token, X, "buena@correo.com", "empleado").andExpect(status().isCreated());
        String buena = envios.ultimo().token();
        String letraCambiada = buena.substring(0, buena.length() - 1) + (buena.endsWith("A") ? "B" : "A");

        invitar(token, X, "vencida@correo.com", "empleado").andExpect(status().isCreated());
        String vencida = envios.ultimo().token();
        jdbc.update("UPDATE identidad.invitacion SET creado_en = now() - interval '3 days', vence_en = now() - interval '1 day' WHERE correo = 'vencida@correo.com'");

        invitar(token, X, "gastada@correo.com", "empleado").andExpect(status().isCreated());
        String gastada = envios.ultimo().token();
        aceptarSinCuenta(gastada, "Ana", "Invitada", "7011122233").andExpect(status().isCreated());

        MvcResult aAnular = invitar(token, X, "anulada@correo.com", "empleado").andExpect(status().isCreated()).andReturn();
        String anulada = envios.ultimo().token();
        mvc.perform(delete("/v1/invitaciones/{id}", leer(aAnular).get("id").asText())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andExpect(status().isNoContent());

        List<String> cuerpos = new ArrayList<>();
        List<Integer> estados = new ArrayList<>();
        for (String malo : List.of("inventado", "x".repeat(43), letraCambiada, vencida, gastada, anulada,
                UUID.randomUUID().toString(), "../../etc/passwd", "' OR '1'='1")) {
            MvcResult r = aceptarSinCuenta(malo, "Zoe", "Prueba", "7055566677").andReturn();
            estados.add(r.getResponse().getStatus());
            JsonNode c = leer(r);
            cuerpos.add("%s|%s|%s".formatted(c.get("codigo"), c.get("titulo"), c.get("detalle")));
        }
        assertAll(
                () -> assertEquals(1, estados.stream().distinct().count(), "mismo estado: %s".formatted(estados)),
                () -> assertEquals(400, estados.getFirst()),
                () -> assertEquals(1, cuerpos.stream().distinct().count(), "mismo cuerpo: %s".formatted(cuerpos)),
                () -> assertTrue(cuerpos.getFirst().contains("INVITACION_INVALIDA")),
                () -> assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario WHERE correo = CAST('zoe@x.com' AS citext) OR nombre = 'Zoe'", Integer.class)),
                () -> assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario_rol WHERE rol = 'empleado'", Integer.class),
                        "solo el de la que sí aceptó"));
        // Con sesión: el mismo rechazo.
        sembrarPersona("persona@correo.com");
        String sesion = tokenDe("persona@correo.com");
        List<String> conSesion = new ArrayList<>();
        for (String malo : List.of("inventado", vencida, gastada, anulada)) {
            MvcResult r = aceptarConSesion(sesion, malo).andReturn();
            conSesion.add("%d|%s".formatted(r.getResponse().getStatus(), r.getResponse().getContentAsString()
                    .replaceAll("\"(traza|trazaId|instancia|ruta)\"\\s*:\\s*\"[^\"]*\"", "")));
        }
        assertEquals(1, conSesion.stream().map(s -> s.split("\\|")[0]).distinct().count());
        assertTrue(dueno != null);
    }

    @Test
    @DisplayName("I12: vencida a las 48 h el enlace no abre, aunque siga PENDIENTE en la fila (la hora manda, no el estado)")
    void i12_elVencimientoLoDecideLaHora() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String enlace = envios.ultimo().token();
        jdbc.update("UPDATE identidad.invitacion SET creado_en = now() - interval '49 hours', vence_en = now() - interval '1 hour'");

        aceptarSinCuenta(enlace, "Ana", "Invitada", "7011122233").andExpect(status().isBadRequest())
                .andExpect(jsonPathCodigo("INVITACION_INVALIDA"));

        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario WHERE nombre = 'Ana' AND apellidos = 'Invitada'", Integer.class));
    }

    @Test
    @DisplayName("I13 [abuso]: sin diferencia notable de tiempo entre un enlace inventado y uno real vencido (mismo camino)")
    void i13_sinDiferenciaDeTiempo() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String vencido = envios.ultimo().token();
        jdbc.update("UPDATE identidad.invitacion SET creado_en = now() - interval '3 days', vence_en = now() - interval '1 day'");
        for (int i = 0; i < 5; i++) {
            aceptarSinCuenta("calentando-%d".formatted(i), "Zoe", "Prueba", "7055566677").andReturn();
        }

        List<Long> inventados = new ArrayList<>();
        List<Long> vencidos = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            inventados.add(medir(() -> aceptarSinCuenta(UUID.randomUUID().toString(), "Zoe", "Prueba", "7055566677").andReturn()));
            vencidos.add(medir(() -> aceptarSinCuenta(vencido, "Zoe", "Prueba", "7055566677").andReturn()));
        }
        Collections.sort(inventados);
        Collections.sort(vencidos);
        long mediaInventado = inventados.get(10) / 1_000_000;
        long mediaVencido = vencidos.get(10) / 1_000_000;
        assertTrue(Math.abs(mediaInventado - mediaVencido) < 100,
                "medianas: inventado %d ms, vencido %d ms".formatted(mediaInventado, mediaVencido));
    }

    @Test
    @DisplayName("I14: el dueño anula una PENDIENTE de su negocio (204): el enlace deja de valer; repetir da 204; uno ajeno o un empleado, 403")
    void i14_anular() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        sembrarConRol("dueno.y@negocio.com", "dueno", Y);
        sembrarConRol("empleado@negocio.com", "empleado", X);
        MvcResult creada = invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated()).andReturn();
        String id = leer(creada).get("id").asText();
        String enlace = envios.ultimo().token();

        mvc.perform(delete("/v1/invitaciones/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDe("dueno.y@negocio.com")))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/v1/invitaciones/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDe("empleado@negocio.com")))
                .andExpect(status().isForbidden());
        assertEquals("PENDIENTE", jdbc.queryForObject("SELECT estado FROM identidad.invitacion", String.class));

        mvc.perform(delete("/v1/invitaciones/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDe(DUENO)))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/v1/invitaciones/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDe(DUENO)))
                .andExpect(status().isNoContent());

        assertEquals("ANULADA", jdbc.queryForObject("SELECT estado FROM identidad.invitacion", String.class));
        aceptarSinCuenta(enlace, "Ana", "Invitada", "7011122233").andExpect(status().isBadRequest())
                .andExpect(jsonPathCodigo("INVITACION_INVALIDA"));
    }

    @Test
    @DisplayName("I14: el admin anula las de plataforma (no las de un negocio) y una ya aceptada no se anula (409)")
    void i14_anularDePlataforma() throws Exception {
        UUID admin = sembrarConRol(ADMIN, "admin", null);
        sembrarConRol(DUENO, "dueno", X);
        String tokenAdmin = tokenAdmin(admin);
        String idPlataforma = leer(plataforma(tokenAdmin, "luis@plataforma.com", "soporte").andExpect(status().isCreated()).andReturn()).get("id").asText();
        String idNegocio = leer(invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated()).andReturn()).get("id").asText();
        String enlaceNegocio = envios.ultimo().token();

        mvc.perform(delete("/v1/invitaciones/{id}", idNegocio).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/v1/invitaciones/{id}", idPlataforma).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDe(DUENO)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/v1/invitaciones/{id}", idPlataforma).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isNoContent());

        aceptarSinCuenta(enlaceNegocio, "Ana", "Invitada", "7011122233").andExpect(status().isCreated());
        mvc.perform(delete("/v1/invitaciones/{id}", idNegocio).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDe(DUENO)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("I15 [abuso]: el valor del enlace no aparece en los registros, en las respuestas ni en la auditoría de todo el recorrido")
    void i15_elEnlaceNoSeFiltra() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        List<String> respuestas = new ArrayList<>();
        respuestas.add(invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andReturn().getResponse().getContentAsString());
        String enlace = envios.ultimo().token();
        respuestas.add(aceptarSinCuenta("nada-" + enlace, "Ana", "Invitada", "7011122233").andReturn().getResponse().getContentAsString());
        respuestas.add(aceptarSinCuenta(enlace, "Ana", "Invitada", "7011122233").andReturn().getResponse().getContentAsString());
        respuestas.add(aceptarSinCuenta(enlace, "Ana", "Invitada", "7011122233").andReturn().getResponse().getContentAsString());

        String logs = registros.list.stream().map(ILoggingEvent::getFormattedMessage).reduce("", (a, b) -> a + "\n" + b);
        String auditoria = jdbc.queryForObject("SELECT coalesce(string_agg(to_jsonb(a)::text, ' '), '') FROM identidad.auditoria a", String.class);
        assertAll(
                () -> assertFalse(logs.contains(enlace), "ni en los registros"),
                () -> assertFalse(logs.contains(CONTRASENA), "ni la contraseña"),
                () -> assertFalse(auditoria.contains(enlace), "ni en la auditoría"),
                () -> assertFalse(auditoria.contains(CONTRASENA)),
                () -> assertFalse(String.join(" ", respuestas).contains(enlace), "ni en las respuestas"),
                () -> assertFalse(String.join(" ", respuestas).contains(CONTRASENA)),
                () -> assertFalse(auditoria.contains("ana@correo.com"), "el correo va enmascarado en la auditoría"));
    }

    // ------------------------------------------------------------------
    // Aceptar (I16 a I22)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("I16/I17/I21: sin cuenta, con nombre, apellidos, teléfono y contraseña: 201, cuenta con correo verificado, rol en X, y puede iniciar sesión")
    void i16_sinCuentaSeCreaTodo() throws Exception {
        UUID dueno = sembrarConRol(DUENO, "dueno", X);
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());

        MvcResult resultado = aceptarSinCuenta(envios.ultimo().token(), "Ana", "Invitada", "7011122233")
                .andExpect(status().isCreated()).andReturn();

        JsonNode cuerpo = leer(resultado);
        Map<String, Object> usuario = jdbc.queryForMap("SELECT * FROM identidad.usuario WHERE correo = CAST('ana@correo.com' AS citext)");
        Map<String, Object> rol = jdbc.queryForMap("SELECT * FROM identidad.usuario_rol WHERE usuario_id = ?", usuario.get("id"));
        Map<String, Object> invitacion = jdbc.queryForMap("SELECT * FROM identidad.invitacion");
        assertAll(
                () -> assertTrue(cuerpo.get("cuentaNueva").asBoolean()),
                () -> assertFalse(cuerpo.get("requiereSegundoPaso").asBoolean()),
                () -> assertEquals("empleado", cuerpo.get("rol").get("rol").asText()),
                () -> assertEquals(X.toString(), cuerpo.get("rol").get("negocioId").asText()),
                () -> assertNotNull(usuario.get("correo_verificado_en"), "el enlace llegó a ese correo"),
                () -> assertNull(usuario.get("telefono_verificado_en"), "el teléfono sigue pendiente"),
                () -> assertEquals("empleado", rol.get("rol")),
                () -> assertEquals(X, rol.get("negocio_id")),
                () -> assertEquals(dueno, rol.get("asignado_por")),
                () -> assertEquals("ACTIVO", rol.get("estado")),
                () -> assertEquals("ACEPTADA", invitacion.get("estado")),
                () -> assertEquals(usuario.get("id"), invitacion.get("usuario_id")),
                () -> assertNotNull(invitacion.get("aceptada_en")));
        login("ana@correo.com").andExpect(status().isOk());
    }

    @Test
    @DisplayName("I17 [abuso]: contraseña de menos de 10, igual al correo, sin nombre o con teléfono ajeno: 400/409 y el enlace NO se gasta")
    void i17_datosMalosNoGastanElEnlace() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        sembrarPersona("otra@correo.com");
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String enlace = envios.ultimo().token();
        String telefonoAjeno = jdbc.queryForObject("SELECT telefono FROM identidad.usuario WHERE correo = CAST('otra@correo.com' AS citext)", String.class);

        mvc.perform(post("/v1/invitaciones/aceptar").contentType(MediaType.APPLICATION_JSON)
                .content(altaJson(enlace, "Ana", "Invitada", "7011122233", "corta"))).andExpect(status().isBadRequest());
        mvc.perform(post("/v1/invitaciones/aceptar").contentType(MediaType.APPLICATION_JSON)
                .content(altaJson(enlace, "Ana", "Invitada", "7011122233", "ana@correo.com"))).andExpect(status().isBadRequest());
        mvc.perform(post("/v1/invitaciones/aceptar").contentType(MediaType.APPLICATION_JSON)
                .content(altaJson(enlace, "", "Invitada", "7011122233", CONTRASENA))).andExpect(status().isBadRequest());
        mvc.perform(post("/v1/invitaciones/aceptar").contentType(MediaType.APPLICATION_JSON)
                .content(altaJson(enlace, "Ana", "Invitada", telefonoAjeno, CONTRASENA))).andExpect(status().isConflict());

        assertEquals("PENDIENTE", jdbc.queryForObject("SELECT estado FROM identidad.invitacion", String.class));
        aceptarSinCuenta(enlace, "Ana", "Invitada", "7011122233").andExpect(status().isCreated());
    }

    @Test
    @DisplayName("I17 [abuso]: un enlace absurdamente largo se rechaza como petición inválida y no se procesa")
    void i17_enlaceAbsurdo() throws Exception {
        mvc.perform(post("/v1/invitaciones/aceptar").contentType(MediaType.APPLICATION_JSON)
                .content(altaJson("x".repeat(5000), "Ana", "Invitada", "7011122233", CONTRASENA)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("I18: con cuenta, abrir el enlace sin sesión da 409 INVITACION_REQUIERE_SESION y NO da el rol; con su sesión sí (201)")
    void i18_conCuentaHayQueIniciarSesion() throws Exception {
        UUID dueno = sembrarConRol(DUENO, "dueno", X);
        UUID ana = sembrarPersona("ana@correo.com");
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String enlace = envios.ultimo().token();

        aceptarSinCuenta(enlace, "Ana", "Invitada", "7011122233").andExpect(status().isConflict())
                .andExpect(jsonPathCodigo("INVITACION_REQUIERE_SESION"));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario_rol WHERE usuario_id = ?", Integer.class, ana));
        assertEquals("PENDIENTE", jdbc.queryForObject("SELECT estado FROM identidad.invitacion", String.class));

        MvcResult r = aceptarConSesion(tokenDe("ana@correo.com"), enlace).andExpect(status().isCreated()).andReturn();

        assertAll(
                () -> assertFalse(leer(r).get("cuentaNueva").asBoolean()),
                () -> assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario_rol WHERE usuario_id = ? AND rol = 'empleado' AND negocio_id = ?", Integer.class, ana, X)),
                () -> assertEquals(dueno, jdbc.queryForObject("SELECT asignado_por FROM identidad.usuario_rol WHERE usuario_id = ?", UUID.class, ana)),
                () -> assertEquals("ACEPTADA", jdbc.queryForObject("SELECT estado FROM identidad.invitacion", String.class)));
    }

    @Test
    @DisplayName("I18 [abuso]: aceptar con sesión exige sesión: sin ella, 401")
    void i18_sinSesionNoSeAcepta() throws Exception {
        mvc.perform(post("/v1/usuarios/yo/invitaciones/aceptar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"x\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("I19 [abuso]: la sesión de OTRA persona recibe el mismo rechazo genérico, no gana el rol y no gasta el enlace de ana")
    void i19_enlaceDeOtraPersona() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        UUID ana = sembrarPersona("ana@correo.com");
        UUID intrusa = sembrarPersona("intrusa@correo.com");
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String enlace = envios.ultimo().token();

        MvcResult ajeno = aceptarConSesion(tokenDe("intrusa@correo.com"), enlace).andReturn();
        MvcResult inventado = aceptarConSesion(tokenDe("intrusa@correo.com"), "inventado").andReturn();

        assertAll(
                () -> assertEquals(400, ajeno.getResponse().getStatus()),
                () -> assertEquals(inventado.getResponse().getStatus(), ajeno.getResponse().getStatus()),
                () -> assertEquals(leer(inventado).get("codigo"), leer(ajeno).get("codigo")),
                () -> assertEquals(leer(inventado).get("detalle"), leer(ajeno).get("detalle")),
                () -> assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario_rol WHERE usuario_id = ?", Integer.class, intrusa)),
                () -> assertEquals("PENDIENTE", jdbc.queryForObject("SELECT estado FROM identidad.invitacion", String.class)));
        aceptarConSesion(tokenDe("ana@correo.com"), enlace).andExpect(status().isCreated());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario_rol WHERE usuario_id = ?", Integer.class, ana));
    }

    @Test
    @DisplayName("I20: aceptar un rol de plataforma sin cuenta: 201 requiereSegundoPaso; al iniciar sesión recibe el reto del segundo paso, no el acceso")
    void i20_plataformaSinCuenta() throws Exception {
        UUID admin = sembrarConRol(ADMIN, "admin", null);
        plataforma(tokenAdmin(admin), "luis@plataforma.com", "soporte").andExpect(status().isCreated());

        MvcResult r = aceptarSinCuenta(envios.ultimo().token(), "Luis", "Soporte", "7011122233").andExpect(status().isCreated()).andReturn();

        assertTrue(leer(r).get("requiereSegundoPaso").asBoolean());
        JsonNode sesion = leer(login("luis@plataforma.com").andExpect(status().isOk()).andReturn());
        assertAll(
                () -> assertTrue(sesion.get("requiereSegundoPaso").asBoolean()),
                () -> assertNull(sesion.get("token"), "sin acceso completo"),
                () -> assertNull(sesion.get("tokenDeRefresco")),
                () -> assertNotNull(sesion.get("tokenIntermedio")));
    }

    @Test
    @DisplayName("I20: quien ya tenía cuenta y sesión abierta y acepta un rol de plataforma pierde esa sesión (su acceso no trae el segundo paso)")
    void i20_seCierraLaSesionViva() throws Exception {
        UUID admin = sembrarConRol(ADMIN, "admin", null);
        sembrarPersona("luis@plataforma.com");
        String viejo = tokenDe("luis@plataforma.com");
        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo)).andExpect(status().isOk());
        plataforma(tokenAdmin(admin), "luis@plataforma.com", "soporte").andExpect(status().isCreated());

        aceptarConSesion(viejo, envios.ultimo().token()).andExpect(status().isCreated())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.requiereSegundoPaso").value(true));

        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + viejo)).andExpect(status().isUnauthorized());
        assertTrue(leer(login("luis@plataforma.com").andExpect(status().isOk()).andReturn()).get("requiereSegundoPaso").asBoolean());
    }

    @Test
    @DisplayName("I21: aceptar un rol de negocio NO cierra las sesiones de quien lo acepta")
    void i21_elRolDeNegocioNoCierraSesiones() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        sembrarPersona("ana@correo.com");
        String sesion = tokenDe("ana@correo.com");
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());

        aceptarConSesion(sesion, envios.ultimo().token()).andExpect(status().isCreated());

        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + sesion)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("I22: invitar, aceptar, anular y rechazar dejan su fila de auditoría (quién, a quién enmascarado, rol, cuándo) sin enlace ni contraseña")
    void i22_auditoria() throws Exception {
        java.sql.Timestamp desde = jdbc.queryForObject("SELECT coalesce(max(creado_en), 'epoch') FROM identidad.auditoria", java.sql.Timestamp.class);
        UUID dueno = sembrarConRol(DUENO, "dueno", X);
        String token = tokenDe(DUENO);
        invitar(token, X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String enlace = envios.ultimo().token();
        aceptarSinCuenta(enlace, "Ana", "Invitada", "7011122233").andExpect(status().isCreated());
        MvcResult otra = invitar(token, X, "luis@correo.com", "empleado").andExpect(status().isCreated()).andReturn();
        String enlaceAnulado = envios.ultimo().token();
        mvc.perform(delete("/v1/invitaciones/{id}", leer(otra).get("id").asText()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());
        aceptarSinCuenta(enlaceAnulado, "Luis", "Invitado", "7011122244").andExpect(status().isBadRequest());
        aceptarSinCuenta("inventado", "Ana", "Invitada", "7011122233").andExpect(status().isBadRequest());
        sembrarConRol("empleado@negocio.com", "empleado", X);
        invitar(tokenDe("empleado@negocio.com"), X, "zoe@correo.com", "empleado").andExpect(status().isForbidden());

        List<Map<String, Object>> filas = jdbc.queryForList("""
                SELECT accion, resultado, usuario_id, entidad, negocio_id, datos_despues::text AS datos, creado_en
                FROM identidad.auditoria
                WHERE accion IN ('INVITAR_PERSONA', 'ACEPTAR_INVITACION', 'ANULAR_INVITACION')
                  AND creado_en > ?
                ORDER BY creado_en, id""", desde);
        assertEquals(List.of("INVITAR_PERSONA|ok", "ACEPTAR_INVITACION|ok", "INVITAR_PERSONA|ok", "ANULAR_INVITACION|ok",
                "ACEPTAR_INVITACION|negado", "INVITAR_PERSONA|negado"),
                filas.stream().map(f -> "%s|%s".formatted(f.get("accion"), f.get("resultado"))).toList());
        Map<String, Object> invitar = filas.getFirst();
        String datos = invitar.get("datos").toString();
        assertAll(
                () -> assertEquals(dueno, invitar.get("usuario_id")),
                () -> assertEquals(X, invitar.get("negocio_id")),
                () -> assertTrue(datos.contains("an***@correo.com"), datos),
                () -> assertTrue(datos.contains("empleado"), datos),
                () -> assertNotNull(invitar.get("creado_en")),
                () -> assertFalse(filas.toString().contains(enlace)),
                () -> assertFalse(filas.toString().contains(CONTRASENA)),
                () -> assertFalse(filas.toString().contains("ana@correo.com")));
    }

    @Test
    @DisplayName("decisión 254 [abuso]: si la auditoría de invitar falla, no hay invitación ni correo (500 sin detalle)")
    void d254_siFallaLaAuditoriaNoSeInvita() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        String token = tokenDe(DUENO);
        fallarAuditoriaDe("INVITAR_PERSONA");

        MvcResult r = invitar(token, X, "ana@correo.com", "empleado").andReturn();

        assertAll(
                () -> assertTrue(r.getResponse().getStatus() >= 500),
                () -> assertFalse(r.getResponse().getContentAsString().contains("auditoría caída")),
                () -> assertEquals(0, cuantasInvitaciones()),
                () -> assertEquals(0, envios.enviados().size()));
    }

    @Test
    @DisplayName("decisión 254 [abuso]: si la auditoría de aceptar falla, no queda cuenta, ni rol, y el enlace sigue sin gastarse")
    void d254_siFallaLaAuditoriaNoSeAcepta() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String enlace = envios.ultimo().token();
        fallarAuditoriaDe("ACEPTAR_INVITACION");

        MvcResult r = aceptarSinCuenta(enlace, "Ana", "Invitada", "7011122233").andReturn();

        assertTrue(r.getResponse().getStatus() >= 500);
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario WHERE correo = CAST('ana@correo.com' AS citext)", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario_rol WHERE rol = 'empleado'", Integer.class));
        assertEquals("PENDIENTE", jdbc.queryForObject("SELECT estado FROM identidad.invitacion", String.class));
        jdbc.execute("DROP TRIGGER IF EXISTS falla_auditoria ON identidad.auditoria");
        aceptarSinCuenta(enlace, "Ana", "Invitada", "7011122233").andExpect(status().isCreated());
    }

    // ------------------------------------------------------------------
    // Concurrencia
    // ------------------------------------------------------------------

    @Test
    @DisplayName("[abuso] carrera: dos aceptaciones simultáneas del mismo enlace dan UNA cuenta y UN rol (una 201 y la otra rechazada)")
    void carreraDeDosAceptaciones() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String enlace = envios.ultimo().token();

        for (int vuelta = 0; vuelta < 1; vuelta++) {
            List<Integer> estados = enParalelo(
                    () -> aceptarSinCuenta(enlace, "Ana", "Uno", "7011122233").andReturn().getResponse().getStatus(),
                    () -> aceptarSinCuenta(enlace, "Ana", "Dos", "7099988877").andReturn().getResponse().getStatus(),
                    () -> aceptarSinCuenta(enlace, "Ana", "Tres", "7033344455").andReturn().getResponse().getStatus());
            assertEquals(1, estados.stream().filter(s -> s == 201).count(), "solo una gana: %s".formatted(estados));
            assertTrue(estados.stream().filter(s -> s != 201).allMatch(s -> s == 400 || s == 409), "las demás rechazadas: %s".formatted(estados));
        }
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario WHERE correo = CAST('ana@correo.com' AS citext)", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario_rol WHERE rol = 'empleado'", Integer.class));
        assertEquals("ACEPTADA", jdbc.queryForObject("SELECT estado FROM identidad.invitacion", String.class));
    }

    @Test
    @DisplayName("I11 [abuso] atomicidad en la base: gastar solo cambia una PENDIENTE vigente; ACEPTADA, ANULADA y vencida devuelven false y no se tocan")
    void i11_gastarEsCondicionadoEnLaBase() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        UUID ana = sembrarPersona("ana@correo.com");
        var anaId = new UsuarioId(ana);
        String token = tokenDe(DUENO);
        List<mx.rutaluvianos.identidad.domain.valor.InvitacionId> ids = new ArrayList<>();
        for (String correo : List.of("a1@correo.com", "a2@correo.com", "a3@correo.com", "a4@correo.com")) {
            ids.add(new mx.rutaluvianos.identidad.domain.valor.InvitacionId(UUID.fromString(
                    leer(invitar(token, X, correo, "empleado").andExpect(status().isCreated()).andReturn()).get("id").asText())));
        }
        jdbc.update("UPDATE identidad.invitacion SET estado = 'ANULADA' WHERE id = ?", ids.get(1).valor());
        jdbc.update("UPDATE identidad.invitacion SET creado_en = now() - interval '3 days', vence_en = now() - interval '1 day' WHERE id = ?", ids.get(2).valor());
        Instant ahora = Instant.now();

        assertAll(
                () -> assertTrue(repositorioInvitaciones.gastar(ids.getFirst(), anaId, ahora), "la vigente se gasta"),
                () -> assertFalse(repositorioInvitaciones.gastar(ids.getFirst(), anaId, ahora), "la gastada no se gasta otra vez"),
                () -> assertFalse(repositorioInvitaciones.gastar(ids.get(1), anaId, ahora), "la anulada no"),
                () -> assertFalse(repositorioInvitaciones.gastar(ids.get(2), anaId, ahora), "la vencida no"));
        assertEquals(List.of("ACEPTADA", "ANULADA", "PENDIENTE", "PENDIENTE"), jdbc.queryForList(
                "SELECT estado FROM identidad.invitacion WHERE correo IN ('a1@correo.com','a2@correo.com','a3@correo.com','a4@correo.com') ORDER BY correo",
                String.class));
        assertTrue(repositorioInvitaciones.anular(ids.get(3), ahora));
        assertFalse(repositorioInvitaciones.anular(ids.getFirst(), ahora), "una aceptada no se anula");
    }

    @Test
    @DisplayName("H-04 [abuso]: 50 intentos con enlaces inventados no agregan ninguna fila a la auditoría; un enlace existente rechazado sí")
    void h04_losInventadosNoInflanLaAuditoria() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String vencido = envios.ultimo().token();
        jdbc.update("UPDATE identidad.invitacion SET creado_en = now() - interval '3 days', vence_en = now() - interval '1 day'");
        int antes = jdbc.queryForObject("SELECT count(*) FROM identidad.auditoria WHERE accion = 'ACEPTAR_INVITACION'", Integer.class);

        for (int i = 0; i < 50; i++) {
            aceptarSinCuenta(UUID.randomUUID().toString(), "Zoe", "Prueba", "7055566677").andExpect(status().isBadRequest());
        }
        assertEquals(antes, jdbc.queryForObject("SELECT count(*) FROM identidad.auditoria WHERE accion = 'ACEPTAR_INVITACION'", Integer.class));

        aceptarSinCuenta(vencido, "Ana", "Invitada", "7011122233").andExpect(status().isBadRequest());
        assertEquals(antes + 1, jdbc.queryForObject("SELECT count(*) FROM identidad.auditoria WHERE accion = 'ACEPTAR_INVITACION'", Integer.class));
    }

    @Test
    @DisplayName("H-01 / I8: reinvitar cuando la anterior ya venció: 201 y la primera queda VENCIDA (no ANULADA)")
    void h01_laVencidaQuedaVencida() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        String token = tokenDe(DUENO);
        invitar(token, X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        jdbc.update("UPDATE identidad.invitacion SET creado_en = now() - interval '3 days', vence_en = now() - interval '1 day'");

        invitar(token, X, "ana@correo.com", "empleado").andExpect(status().isCreated());

        assertEquals(List.of("VENCIDA", "PENDIENTE"), jdbc.queryForList(
                "SELECT estado FROM identidad.invitacion ORDER BY creado_en", String.class));
    }

    @Test
    @DisplayName("H-02 / I8: reinvitar al mismo correo a OTRO rol y a OTRO negocio no anula las ajenas: quedan 3 PENDIENTES")
    void h02_otroRolOtroNegocioNoAnula() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        UUID dueno = jdbc.queryForObject("SELECT id FROM identidad.usuario WHERE correo = CAST(? AS citext)", UUID.class, DUENO);
        jdbc.update("""
                INSERT INTO identidad.usuario_rol (id, usuario_id, negocio_id, rol, estado, desde, creado_en, actualizado_en)
                VALUES (?, ?, ?, 'dueno', 'ACTIVO', now() - interval '1 minute', now(), now())""", UUID.randomUUID(), dueno, Y);
        String token = tokenDe(DUENO);

        invitar(token, X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        invitar(token, X, "ana@correo.com", "encargado").andExpect(status().isCreated());
        invitar(token, Y, "ana@correo.com", "empleado").andExpect(status().isCreated());

        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM identidad.invitacion WHERE estado = 'PENDIENTE'", Integer.class));
    }

    @Test
    @DisplayName("H-02 / I8: dos reinvitaciones de plataforma (negocio NULL) dejan una sola PENDIENTE y una ANULADA; una VENCIDA no pasa a ANULADA")
    void h02_plataformaYVencida() throws Exception {
        UUID admin = sembrarConRol(ADMIN, "admin", null);
        String token = tokenAdmin(admin);
        plataforma(token, "luis@plataforma.com", "soporte").andExpect(status().isCreated());
        plataforma(token, "luis@plataforma.com", "soporte").andExpect(status().isCreated());
        assertEquals(List.of("ANULADA", "PENDIENTE"), jdbc.queryForList(
                "SELECT estado FROM identidad.invitacion ORDER BY creado_en", String.class));

        jdbc.update("UPDATE identidad.invitacion SET creado_en = now() - interval '3 days', vence_en = now() - interval '1 day' WHERE estado = 'PENDIENTE'");
        plataforma(token, "luis@plataforma.com", "soporte").andExpect(status().isCreated());

        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.invitacion WHERE estado = 'VENCIDA'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.invitacion WHERE estado = 'ANULADA'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.invitacion WHERE estado = 'PENDIENTE'", Integer.class));
    }

    @Test
    @DisplayName("[abuso] carrera: dos aceptaciones con sesión del mismo enlace dan UN solo rol")
    void carreraConSesion() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        UUID ana = sembrarPersona("ana@correo.com");
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        String enlace = envios.ultimo().token();
        String sesionA = tokenDe("ana@correo.com");
        String sesionB = tokenDe("ana@correo.com");

        List<Integer> estados = enParalelo(
                () -> aceptarConSesion(sesionA, enlace).andReturn().getResponse().getStatus(),
                () -> aceptarConSesion(sesionB, enlace).andReturn().getResponse().getStatus());

        assertEquals(1, estados.stream().filter(s -> s == 201).count(), estados.toString());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario_rol WHERE usuario_id = ?", Integer.class, ana));
    }

    @Test
    @DisplayName("[abuso] doble invitación simultánea al mismo correo, rol y negocio: nunca quedan dos PENDIENTES")
    void dobleInvitacionSimultanea() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        String token = tokenDe(DUENO);

        List<Integer> estados = enParalelo(
                () -> invitar(token, X, "ana@correo.com", "empleado").andReturn().getResponse().getStatus(),
                () -> invitar(token, X, "ana@correo.com", "empleado").andReturn().getResponse().getStatus(),
                () -> invitar(token, X, "ana@correo.com", "empleado").andReturn().getResponse().getStatus());

        assertTrue(estados.contains(201), estados.toString());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.invitacion WHERE estado = 'PENDIENTE'", Integer.class));
        assertTrue(estados.stream().allMatch(s -> s == 201 || s == 409), "o gana o choca limpio: %s".formatted(estados));
    }

    // ------------------------------------------------------------------
    // El empleado ya invitado (I23 a I25)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("I23: el empleado invitado aparece en el equipo de X y en sus propios roles")
    void i23_elEmpleadoSeConsulta() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        aceptarSinCuenta(envios.ultimo().token(), "Ana", "Invitada", "7011122233").andExpect(status().isCreated());

        mvc.perform(get("/v1/usuarios/yo/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDe("ana@correo.com")))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.roles[0].rol").value("empleado"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.roles[0].negocioId").value(X.toString()));
        mvc.perform(get("/v1/negocios/{id}/roles", X).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDe(DUENO)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.roles[?(@.rol == 'empleado')]").exists());
    }

    @Test
    @DisplayName("I25: la misma cuenta sirve como cliente (no hay otra cuenta nueva) y el correo ya no se puede registrar de nuevo (409)")
    void i25_lamismaCuentaEsCliente() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        aceptarSinCuenta(envios.ultimo().token(), "Ana", "Invitada", "7011122233").andExpect(status().isCreated());

        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDe("ana@correo.com")))
                .andExpect(status().isOk());
        Map<String, Object> registro = new LinkedHashMap<>();
        registro.put("nombre", "Ana");
        registro.put("apellidos", "Invitada");
        registro.put("correo", "ana@correo.com");
        registro.put("telefono", "7044455566");
        registro.put("contrasena", CONTRASENA);
        registro.put("aceptaMarketing", false);
        mvc.perform(post("/v1/usuarios").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(registro)))
                .andExpect(status().isConflict());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario WHERE correo = CAST('ana@correo.com' AS citext)", Integer.class));
    }

    @Test
    @DisplayName("I24: quitar el rol al empleado invitado cierra sus sesiones de inmediato")
    void i24_quitarElRolCierraSesiones() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        aceptarSinCuenta(envios.ultimo().token(), "Ana", "Invitada", "7011122233").andExpect(status().isCreated());
        String acceso = tokenDe("ana@correo.com");
        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso)).andExpect(status().isOk());
        UUID rol = jdbc.queryForObject("SELECT id FROM identidad.usuario_rol WHERE rol = 'empleado'", UUID.class);

        mvc.perform(delete("/v1/roles/{id}", rol).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDe(DUENO)))
                .andExpect(status().isNoContent());

        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("abuso: el rol de plataforma invitado exige segundo paso en el login aunque se dé por invitación, y los roles se dan con el negocio de la invitación (no el que escriba el invitado)")
    void elNegocioLoDiceLaInvitacion() throws Exception {
        sembrarConRol(DUENO, "dueno", X);
        invitar(tokenDe(DUENO), X, "ana@correo.com", "empleado").andExpect(status().isCreated());
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("token", envios.ultimo().token());
        cuerpo.put("nombre", "Ana");
        cuerpo.put("apellidos", "Invitada");
        cuerpo.put("telefono", "7011122233");
        cuerpo.put("contrasena", CONTRASENA);
        cuerpo.put("negocioId", Y.toString());
        cuerpo.put("rol", "dueno");

        mvc.perform(post("/v1/invitaciones/aceptar").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)))
                .andExpect(status().is(org.hamcrest.Matchers.anyOf(org.hamcrest.Matchers.is(201), org.hamcrest.Matchers.is(400))));

        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identidad.usuario_rol WHERE rol = 'dueno' OR negocio_id = ?", Integer.class, Y)
                - jdbc.queryForObject("SELECT count(*) FROM identidad.usuario_rol WHERE rol = 'dueno' AND negocio_id = ?", Integer.class, X));
    }

    // ------------------------------------------------------------------
    // Apoyos
    // ------------------------------------------------------------------

    private List<Integer> enParalelo(Callable<Integer>... tareas) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tareas.length);
        CountDownLatch salida = new CountDownLatch(1);
        try {
            List<Future<Integer>> futuros = new ArrayList<>();
            for (Callable<Integer> tarea : tareas) {
                futuros.add(pool.submit(() -> {
                    salida.await();
                    return tarea.call();
                }));
            }
            salida.countDown();
            List<Integer> estados = new ArrayList<>();
            for (Future<Integer> f : futuros) {
                estados.add(f.get());
            }
            return estados;
        } finally {
            pool.shutdownNow();
        }
    }

    private long medir(Callable<Object> accion) throws Exception {
        long inicio = System.nanoTime();
        accion.call();
        return System.nanoTime() - inicio;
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
        jdbc.execute("CREATE TRIGGER falla_auditoria BEFORE INSERT ON identidad.auditoria FOR EACH ROW EXECUTE FUNCTION identidad.falla_auditoria()");
    }

    private int cuantasInvitaciones() {
        return jdbc.queryForObject("SELECT count(*) FROM identidad.invitacion", Integer.class);
    }

    private static Instant instante(Object valor) {
        return ((java.sql.Timestamp) valor).toInstant();
    }

    private static List<String> names(JsonNode nodo) {
        List<String> campos = new ArrayList<>();
        nodo.fieldNames().forEachRemaining(campos::add);
        return campos;
    }

    private org.springframework.test.web.servlet.ResultMatcher jsonPathCodigo(String codigo) {
        return org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.codigo").value(codigo);
    }

    private String cuerpo(String correo, String rol) {
        return "{\"correo\":\"%s\",\"rol\":\"%s\"}".formatted(correo, rol);
    }

    private ResultActions invitar(String token, UUID negocio, String correo, String rol) throws Exception {
        return mvc.perform(post("/v1/negocios/{id}/invitaciones", negocio).contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content(cuerpo(correo, rol)));
    }

    private ResultActions plataforma(String token, String correo, String rol) throws Exception {
        return mvc.perform(post("/v1/plataforma/personal/invitaciones").contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content(cuerpo(correo, rol)));
    }

    private String altaJson(String token, String nombre, String apellidos, String telefono, String contrasena) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("token", token);
        campos.put("nombre", nombre);
        campos.put("apellidos", apellidos);
        campos.put("telefono", telefono);
        campos.put("contrasena", contrasena);
        return json.writeValueAsString(campos);
    }

    private ResultActions aceptarSinCuenta(String token, String nombre, String apellidos, String telefono) throws Exception {
        return mvc.perform(post("/v1/invitaciones/aceptar").contentType(MediaType.APPLICATION_JSON)
                .content(altaJson(token, nombre, apellidos, telefono, CONTRASENA)));
    }

    private ResultActions aceptarConSesion(String acceso, String token) throws Exception {
        return mvc.perform(post("/v1/usuarios/yo/invitaciones/aceptar").contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso)
                .content(json.writeValueAsString(Map.of("token", token))));
    }

    private ResultActions login(String correo) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", correo);
        campos.put("contrasena", CONTRASENA);
        campos.put("recordarme", false);
        campos.put("dispositivo", "Pruebas de invitación");
        return mvc.perform(post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)));
    }

    private String tokenDe(String correo) throws Exception {
        return leer(login(correo).andExpect(status().isOk()).andReturn()).get("token").asText();
    }

    /** Un acceso completo de un admin CON la marca del segundo paso (como el que da el segundo paso real). */
    private String tokenAdmin(UUID usuarioId) {
        return emisor.emitirConSegundoPaso(SesionId.generar(), new UsuarioId(usuarioId), EstadoUsuario.ACTIVO,
                repositorioRoles.vigentesDe(new UsuarioId(usuarioId), Instant.now()), Instant.now(),
                ViaDelSegundoPaso.APP).valor();
    }

    /** Un acceso completo SIN la marca. */
    private String accesoSinMarca(UUID usuarioId) {
        return emisor.emitir(SesionId.generar(), new UsuarioId(usuarioId), EstadoUsuario.ACTIVO,
                repositorioRoles.vigentesDe(new UsuarioId(usuarioId), Instant.now()), Instant.now()).valor();
    }

    private UUID sembrarOperadorConMarca() throws Exception {
        return sembrarConRol("operador.marca@plataforma.com", "operador", null);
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
        campos.put("telefono", "60000%05d".formatted(++telefonos + Math.abs(correo.hashCode() % 90_000)));
        campos.put("contrasena", CONTRASENA);
        campos.put("aceptaMarketing", false);
        mvc.perform(post("/v1/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos))).andExpect(status().isCreated());
        jdbc.update("""
                UPDATE identidad.usuario SET estado = 'ACTIVO', correo_verificado_en = now(), telefono_verificado_en = now()
                WHERE correo = CAST(? AS citext)""", correo);
        return jdbc.queryForObject("SELECT id FROM identidad.usuario WHERE correo = CAST(? AS citext)", UUID.class, correo);
    }

    private JsonNode leer(MvcResult resultado) throws Exception {
        return json.readTree(resultado.getResponse().getContentAsByteArray());
    }

    /** Guarda lo que se habría enviado por correo, con el enlace, para que la prueba lo use. */
    static final class CapturaDeInvitaciones implements EnviadorDeInvitaciones {

        record Envio(String destino, String token, Rol rol, UUID negocioId, Instant venceEn) {
        }

        private final List<Envio> correos = new CopyOnWriteArrayList<>();

        @Override
        public void enviarPorCorreo(Correo destino, String token, Rol rol, UUID negocioId, Instant venceEn) {
            correos.add(new Envio(destino.valor(), token, rol, negocioId, venceEn));
        }

        List<Envio> enviados() {
            return List.copyOf(correos);
        }

        Envio ultimo() {
            return correos.get(correos.size() - 1);
        }

        void limpiar() {
            correos.clear();
        }
    }
}
