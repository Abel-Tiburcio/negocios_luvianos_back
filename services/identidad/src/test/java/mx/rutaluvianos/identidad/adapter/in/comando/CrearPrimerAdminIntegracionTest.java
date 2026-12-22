package mx.rutaluvianos.identidad.adapter.in.comando;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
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
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import mx.rutaluvianos.identidad.AplicacionIdentidad;
import mx.rutaluvianos.identidad.adapter.in.rest.ClavesDeJwtDePrueba;
import mx.rutaluvianos.identidad.application.dto.OrigenDelComando;
import mx.rutaluvianos.identidad.application.dto.PrimerAdminCreado;
import mx.rutaluvianos.identidad.application.dto.SolicitudDePrimerAdmin;
import mx.rutaluvianos.identidad.application.port.entrada.CrearPrimerAdmin;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaNoRegistrada;
import mx.rutaluvianos.identidad.domain.error.CorreoDeAdminYaEnUso;
import mx.rutaluvianos.identidad.domain.error.PrimerAdminYaExiste;
import mx.rutaluvianos.identidad.domain.politica.Totp;

/**
 * Cambio A (docs/83 §5) contra el contexto completo, Flyway y un PostgreSQL 16 real: A1, A2, A3, A4
 * (carrera de hilos), A5, A8, A9 y el primer inicio de sesion del admin (A7, solo la parte del cambio S).
 *
 * <p>Cada prueba sale de la columna «Entonces» de docs/83 §5. Las de abuso llevan {@code [abuso]}.
 * El comando y el script de shell, de punta a punta con procesos reales, estan en
 * {@code CrearAdminScriptTest}.</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class CrearPrimerAdminIntegracionTest {

    private static final OrigenDelComando ORIGEN = new OrigenDelComando("rafa", "servidor-casa", null);
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final String CONTRASENA_CLIENTE = "una frase muy larga 2026";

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
    private CrearPrimerAdmin crearPrimerAdmin;
    @Autowired
    private ServicioHash servicioHash;
    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ApplicationContext contexto;
    @Autowired
    private RequestMappingHandlerMapping rutas;

    private ListAppender<ILoggingEvent> registros;
    private Level nivelAnterior;
    private int telefonos;

    @BeforeEach
    void baseLimpia() {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
        // `auditoria` es inmutable (V5): no se trunca; cada prueba mira solo las filas de la accion que le toca.
        registros = new ListAppender<>();
        registros.start();
        Logger raiz = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        nivelAnterior = raiz.getLevel();
        raiz.setLevel(Level.DEBUG);
        raiz.addAppender(registros);
        telefonos = 0;
    }

    @AfterEach
    void restaurar() {
        Logger raiz = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        raiz.detachAppender(registros);
        raiz.setLevel(nivelAnterior);
        jdbc.execute("DROP TRIGGER IF EXISTS falla_auditoria ON identidad.auditoria");
        jdbc.execute("DROP TRIGGER IF EXISTS falla_rol ON identidad.usuario_rol");
    }

    private SolicitudDePrimerAdmin solicitud(String correo) {
        return new SolicitudDePrimerAdmin("Rafael", "Vega Torres", correo,
                "72200%05d".formatted(++telefonos));
    }

    private int cuenta(String consulta, Object... argumentos) {
        return jdbc.queryForObject(consulta, Integer.class, argumentos);
    }

    private int admins() {
        return cuenta("SELECT count(*) FROM identidad.usuario_rol WHERE rol = 'admin'");
    }

    // ------------------------------------------------------------------
    // A1 y A7 (la parte del cambio S): el primer inicio de sesion
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A1: crea usuario ACTIVO con correo y telefono verificados, rol admin y hash Argon2id")
    void a1_creaAdminActivoYVerificado() {
        PrimerAdminCreado creado = crearPrimerAdmin.ejecutar(solicitud("dueno@rutaluvianos.com"), ORIGEN);

        Map<String, Object> fila = jdbc.queryForMap("""
                SELECT estado, correo_verificado_en IS NOT NULL AS correo_ok,
                       telefono_verificado_en IS NOT NULL AS telefono_ok, contrasena_hash, correo::text AS correo
                FROM identidad.usuario WHERE id = ?""", creado.id().valor());
        Map<String, Object> rol = jdbc.queryForMap("""
                SELECT rol, estado, negocio_id, asignado_por FROM identidad.usuario_rol WHERE usuario_id = ?""",
                creado.id().valor());
        assertAll(
                () -> assertEquals("ACTIVO", fila.get("estado")),
                () -> assertEquals(true, fila.get("correo_ok")),
                () -> assertEquals(true, fila.get("telefono_ok")),
                () -> assertEquals("dueno@rutaluvianos.com", fila.get("correo")),
                () -> assertTrue(((String) fila.get("contrasena_hash")).startsWith("$argon2id$"), "hash Argon2id"),
                () -> assertTrue(servicioHash.coincide(creado.contrasenaTemporal(),
                        (String) fila.get("contrasena_hash")), "el hash es el de la contraseña mostrada"),
                () -> assertEquals("admin", rol.get("rol")),
                () -> assertEquals("ACTIVO", rol.get("estado")),
                () -> assertNull(rol.get("negocio_id")),
                () -> assertNull(rol.get("asignado_por")),
                () -> assertEquals(1, cuenta("SELECT count(*) FROM identidad.usuario")),
                () -> assertEquals(1, admins()));
    }

    @Test
    @DisplayName("A1/A7 (T1/T2): el primer login pide cambiar la temporal; ya cambiada, devuelve el desafio CONFIGURAR; sin completarlo no hay acceso")
    void a1_elPrimerLoginExigeElSegundoPaso() throws Exception {
        PrimerAdminCreado creado = crearPrimerAdmin.ejecutar(solicitud("dueno@rutaluvianos.com"), ORIGEN);

        JsonNode primero = leer(login("dueno@rutaluvianos.com", creado.contrasenaTemporal())
                .andExpect(status().isOk()).andReturn());
        assertTrue(primero.get("requiereCambioDeContrasena").asBoolean(), "la temporal obliga a cambiarla primero");
        assertNull(primero.get("requiereSegundoPaso"), "todavia no hay desafio del segundo paso");
        assertNull(primero.get("token"), "ni acceso");
        String nueva = cambiarLaTemporal(primero.get("tokenIntermedio").asText());

        JsonNode desafio = leer(login("dueno@rutaluvianos.com", nueva)
                .andExpect(status().isOk()).andReturn());
        String intermedio = desafio.get("tokenIntermedio").asText();
        assertAll(
                () -> assertTrue(desafio.get("requiereSegundoPaso").asBoolean()),
                () -> assertEquals("CONFIGURAR", desafio.get("estado").asText()),
                () -> assertNull(desafio.get("token"), "no hay acceso completo"),
                () -> assertNull(desafio.get("tokenDeRefresco"), "ni refresco"),
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.sesion WHERE usuario_id = ?",
                        creado.id().valor()), "no se abre ninguna sesion"));

        // Con el acceso intermedio no entra a nada: ni a su perfil, ni a /v1/admin.
        for (String ruta : List.of("/v1/usuarios/yo", "/v1/usuarios/yo/roles", "/v1/admin/prueba")) {
            mvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio))
                    .andExpect(status().isUnauthorized());
        }
        // Con una contraseña distinta, ni el desafio.
        login("dueno@rutaluvianos.com", creado.contrasenaTemporal() + "x").andExpect(status().isUnauthorized());
        // La temporal ya no sirve: se cambió (T6).
        login("dueno@rutaluvianos.com", creado.contrasenaTemporal()).andExpect(status().isUnauthorized());
    }

    /** Cambia la contraseña temporal con el acceso intermedio de cambio (docs/85 §4) y devuelve la nueva. */
    private String cambiarLaTemporal(String intermedioDeCambio) throws Exception {
        String nueva = "contrasena-nueva-del-admin-2026";
        mvc.perform(post("/v1/sesiones/cambio-contrasena")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedioDeCambio)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nueva", nueva))))
                .andExpect(status().isNoContent());
        return nueva;
    }

    @Test
    @DisplayName("A1: tras configurar la app y dar el codigo, el admin recibe su acceso con rol admin y marca mfa")
    void a1_completandoElSegundoPasoEntra() throws Exception {
        PrimerAdminCreado creado = crearPrimerAdmin.ejecutar(solicitud("dueno@rutaluvianos.com"), ORIGEN);
        String nueva = cambiarLaTemporal(leer(login("dueno@rutaluvianos.com", creado.contrasenaTemporal())
                .andReturn()).get("tokenIntermedio").asText());
        String intermedio = leer(login("dueno@rutaluvianos.com", nueva).andReturn())
                .get("tokenIntermedio").asText();

        JsonNode configuracion = leer(mvc.perform(post("/v1/sesiones/segundo-paso/app")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio)).andExpect(status().isOk()).andReturn());
        assertEquals(8, configuracion.get("codigosDeRecuperacion").size(), "los 8 codigos de recuperacion");
        long paso = Totp.pasoDe(Instant.now(), Duration.ofSeconds(30));
        String codigo = Totp.codigo(base32(configuracion.get("secreto").asText()), paso, 6);
        JsonNode sesion = leer(mvc.perform(post("/v1/sesiones/segundo-paso/verificacion")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("codigo", codigo))))
                .andExpect(status().isOk()).andReturn());

        String token = sesion.get("token").asText();
        JsonNode claims = claimsDe(token);
        assertAll(
                () -> assertEquals("admin", claims.get("rol").elements().next().asText().split(":")[0]),
                () -> assertTrue(claims.get("amr").toString().contains("mfa")),
                () -> assertEquals(1, cuenta("SELECT count(*) FROM identidad.sesion WHERE usuario_id = ?",
                        creado.id().valor())));
        mvc.perform(get("/v1/admin/prueba").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------
    // A2 y A6: la contraseña no queda en ningun lado
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A2/A6: la contraseña temporal no aparece en ninguna tabla ni en ningun registro (nivel DEBUG)")
    void a2_laContrasenaNoQuedaEnNingunLado() {
        PrimerAdminCreado creado = crearPrimerAdmin.ejecutar(solicitud("dueno@rutaluvianos.com"), ORIGEN);
        String contrasena = creado.contrasenaTemporal();

        List<String> tablas = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'identidad' AND table_type = 'BASE TABLE'""", String.class);
        List<String> contaminadas = new ArrayList<>();
        for (String tabla : tablas) {
            int conLaContrasena = jdbc.queryForObject(
                    "SELECT count(*) FROM identidad.\"%s\" t WHERE t::text LIKE ?".formatted(tabla),
                    Integer.class, "%" + contrasena + "%");
            if (conLaContrasena > 0) {
                contaminadas.add(tabla);
            }
        }
        List<String> mensajes = new ArrayList<>();
        for (ILoggingEvent evento : registros.list) {
            mensajes.add(evento.getFormattedMessage());
            if (evento.getThrowableProxy() != null) {
                mensajes.add(ThrowableProxyUtil.asString(evento.getThrowableProxy()));
            }
        }
        assertAll(
                () -> assertEquals(List.of(), contaminadas, "ninguna tabla guarda la contraseña en claro"),
                () -> assertFalse(String.join("\n", mensajes).contains(contrasena), "ni un solo registro la trae"),
                () -> assertFalse(creado.toString().contains(contrasena)));
    }

    @Test
    @DisplayName("A2: dos corridas en bases distintas dan contraseñas distintas (no hay contraseña fija)")
    void a2_noEsUnaContrasenaFija() {
        String primera = crearPrimerAdmin.ejecutar(solicitud("uno@rutaluvianos.com"), ORIGEN).contrasenaTemporal();
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        String segunda = crearPrimerAdmin.ejecutar(solicitud("uno@rutaluvianos.com"), ORIGEN).contrasenaTemporal();

        assertFalse(primera.equals(segunda));
    }

    // ------------------------------------------------------------------
    // A3: ya hay admin
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A3 [abuso]: con un admin ya creado, otra corrida se niega y no cambia nada en usuarios ni roles")
    void a3_segundaCorridaSeNiega() {
        PrimerAdminCreado primero = crearPrimerAdmin.ejecutar(solicitud("dueno@rutaluvianos.com"), ORIGEN);
        String hashAntes = jdbc.queryForObject("SELECT contrasena_hash FROM identidad.usuario WHERE id = ?",
                String.class, primero.id().valor());
        int negadasAntes = cuenta("SELECT count(*) FROM identidad.auditoria WHERE accion = 'CREAR_PRIMER_ADMIN' AND resultado = 'negado'");

        assertThrows(PrimerAdminYaExiste.class, () -> crearPrimerAdmin.ejecutar(
                solicitud("otro@rutaluvianos.com"), ORIGEN));

        assertAll(
                () -> assertEquals(1, cuenta("SELECT count(*) FROM identidad.usuario")),
                () -> assertEquals(1, admins()),
                () -> assertEquals(hashAntes, jdbc.queryForObject("SELECT contrasena_hash FROM identidad.usuario WHERE id = ?",
                        String.class, primero.id().valor()), "la contraseña del primero no cambio"),
                () -> assertEquals(negadasAntes + 1, cuenta("SELECT count(*) FROM identidad.auditoria WHERE accion = 'CREAR_PRIMER_ADMIN' AND resultado = 'negado'"),
                        "el intento queda en la auditoria como negado"));
    }

    @Test
    @DisplayName("A3 [abuso]: tambien se niega si el unico admin esta SUSPENDIDO, y con el mismo correo del admin")
    void a3_adminSuspendidoOMismoCorreoSeNiega() {
        PrimerAdminCreado primero = crearPrimerAdmin.ejecutar(solicitud("dueno@rutaluvianos.com"), ORIGEN);
        jdbc.update("UPDATE identidad.usuario_rol SET estado = 'SUSPENDIDO' WHERE usuario_id = ?", primero.id().valor());

        assertThrows(PrimerAdminYaExiste.class, () -> crearPrimerAdmin.ejecutar(
                solicitud("otro@rutaluvianos.com"), ORIGEN));
        assertThrows(PrimerAdminYaExiste.class, () -> crearPrimerAdmin.ejecutar(
                solicitud("dueno@rutaluvianos.com"), ORIGEN));
        assertEquals(1, cuenta("SELECT count(*) FROM identidad.usuario"));
    }

    // ------------------------------------------------------------------
    // A4: la carrera
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A4 [abuso]: 8 corridas a la vez en una base sin admin crean EXACTAMENTE uno; las demas se niegan")
    void a4_ochoCorridasSimultaneasCreanUnSoloAdmin() throws Exception {
        int hilos = 8;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CyclicBarrier salida = new CyclicBarrier(hilos);
        List<Future<Object>> futuros = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            SolicitudDePrimerAdmin solicitud = solicitud("admin%d@rutaluvianos.com".formatted(i));
            Callable<Object> corrida = () -> {
                salida.await();
                try {
                    return crearPrimerAdmin.ejecutar(solicitud, ORIGEN);
                } catch (RuntimeException rechazo) {
                    return rechazo;
                }
            };
            futuros.add(pool.submit(corrida));
        }
        List<Object> resultados = new ArrayList<>();
        try {
            for (Future<Object> futuro : futuros) {
                resultados.add(futuro.get());
            }
        } catch (ExecutionException fallo) {
            throw new AssertionError("una corrida fallo por algo distinto a un rechazo", fallo);
        } finally {
            pool.shutdownNow();
        }

        long creados = resultados.stream().filter(PrimerAdminCreado.class::isInstance).count();
        long negados = resultados.stream().filter(PrimerAdminYaExiste.class::isInstance).count();
        assertAll(
                () -> assertEquals(1, creados, "solo una creo al admin: " + resultados),
                () -> assertEquals(hilos - 1, negados, "las demas se negaron por 'ya existe admin': " + resultados),
                () -> assertEquals(1, admins()),
                () -> assertEquals(1, cuenta("SELECT count(*) FROM identidad.usuario"), "y no sobro ninguna cuenta"));
    }

    @Test
    @DisplayName("A4 [abuso]: ocho corridas con el MISMO correo tampoco dejan dos cuentas ni un error 500")
    void a4_mismoCorreoEnCarrera() throws Exception {
        int hilos = 8;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CyclicBarrier salida = new CyclicBarrier(hilos);
        List<Future<Object>> futuros = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            SolicitudDePrimerAdmin solicitud = new SolicitudDePrimerAdmin("Rafael", "Vega", "dueno@rutaluvianos.com",
                    "72211%05d".formatted(i));
            futuros.add(pool.submit(() -> {
                salida.await();
                try {
                    return crearPrimerAdmin.ejecutar(solicitud, ORIGEN);
                } catch (RuntimeException rechazo) {
                    return rechazo;
                }
            }));
        }
        List<Object> resultados = new ArrayList<>();
        for (Future<Object> futuro : futuros) {
            resultados.add(futuro.get());
        }
        pool.shutdownNow();

        assertAll(
                () -> assertEquals(1, resultados.stream().filter(PrimerAdminCreado.class::isInstance).count()),
                () -> assertTrue(resultados.stream().filter(r -> !(r instanceof PrimerAdminCreado))
                        .allMatch(PrimerAdminYaExiste.class::isInstance), "solo rechazos de negocio: " + resultados),
                () -> assertEquals(1, admins()));
    }

    // ------------------------------------------------------------------
    // A5: ninguna cuenta se convierte
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A5 [abuso]: el correo de una cuenta NO admin se niega; la cuenta no recibe rol ni cambia su contraseña")
    void a5_correoDeUnClienteSeNiega() throws Exception {
        registrarCliente("ana@correo.com");
        String hashAntes = jdbc.queryForObject("SELECT contrasena_hash FROM identidad.usuario WHERE correo = 'ana@correo.com'", String.class);

        assertThrows(CorreoDeAdminYaEnUso.class, () -> crearPrimerAdmin.ejecutar(solicitud("ana@correo.com"), ORIGEN));
        assertThrows(CorreoDeAdminYaEnUso.class, () -> crearPrimerAdmin.ejecutar(solicitud("ANA@Correo.COM"), ORIGEN));

        assertAll(
                () -> assertEquals(0, admins(), "nadie quedo como admin"),
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario_rol")),
                () -> assertEquals(1, cuenta("SELECT count(*) FROM identidad.usuario")),
                () -> assertEquals("PENDIENTE", jdbc.queryForObject("SELECT estado FROM identidad.usuario WHERE correo = 'ana@correo.com'", String.class),
                        "la cuenta no se activo ni se verifico por la puerta de atras"),
                () -> assertEquals(hashAntes, jdbc.queryForObject("SELECT contrasena_hash FROM identidad.usuario WHERE correo = 'ana@correo.com'", String.class)));
    }

    @Test
    @DisplayName("A5 [abuso]: una cuenta dada de baja o bloqueada con ese correo tambien lo ocupa")
    void a5_cuentaDeBajaOBloqueadaTambienOcupaElCorreo() throws Exception {
        registrarCliente("baja@correo.com");
        registrarCliente("bloqueada@correo.com");
        jdbc.update("""
                UPDATE identidad.usuario SET estado = 'BAJA', baja_en = now(), baja_motivo = 'prueba',
                       nombre = 'Usuario', apellidos = 'Anónimo', telefono = '+520000000000'
                WHERE correo = 'baja@correo.com'""");
        jdbc.update("""
                UPDATE identidad.usuario SET estado = 'BLOQUEADO', bloqueado_en = now(), bloqueo_motivo = 'prueba'
                WHERE correo = 'bloqueada@correo.com'""");

        assertThrows(CorreoDeAdminYaEnUso.class, () -> crearPrimerAdmin.ejecutar(solicitud("baja@correo.com"), ORIGEN));
        assertThrows(CorreoDeAdminYaEnUso.class, () -> crearPrimerAdmin.ejecutar(solicitud("bloqueada@correo.com"), ORIGEN));
        assertEquals(0, admins());
    }

    @Test
    @DisplayName("A5 [abuso]: un telefono ya usado por una cuenta tambien se niega")
    void a5_telefonoDeUnaCuentaSeNiega() throws Exception {
        registrarCliente("ana@correo.com");
        String telefono = jdbc.queryForObject("SELECT telefono FROM identidad.usuario WHERE correo = 'ana@correo.com'", String.class);

        assertThrows(mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado.class, () -> crearPrimerAdmin.ejecutar(
                new SolicitudDePrimerAdmin("Rafael", "Vega", "nuevo@rutaluvianos.com", telefono), ORIGEN));
        assertEquals(0, admins());
    }

    // ------------------------------------------------------------------
    // A9: auditoria, y que no haya admin sin ella
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A9: queda UNA fila «primer admin creado» con quien lo corrio y desde donde, sin datos sensibles")
    void a9_auditoriaEnLaBase() {
        PrimerAdminCreado creado = crearPrimerAdmin.ejecutar(solicitud("dueno@rutaluvianos.com"),
                new OrigenDelComando("rafa", "servidor-casa", "ana"));

        Map<String, Object> fila = jdbc.queryForMap("""
                SELECT accion, entidad, entidad_id, usuario_id, resultado, origen, datos_despues::text AS despues,
                       datos_antes IS NULL AS sin_antes, ip IS NULL AS sin_ip
                FROM identidad.auditoria WHERE entidad_id = ?""", creado.id().valor());
        String despues = (String) fila.get("despues");
        assertAll(
                () -> assertEquals("CREAR_PRIMER_ADMIN", fila.get("accion")),
                () -> assertEquals("usuario", fila.get("entidad")),
                () -> assertEquals("ok", fila.get("resultado")),
                () -> assertEquals("sistema", fila.get("origen")),
                () -> assertNull(fila.get("usuario_id")),
                () -> assertTrue(despues.contains("\"usuario_del_sistema\": \"rafa\""), despues),
                () -> assertTrue(despues.contains("\"host\": \"servidor-casa\""), despues),
                () -> assertTrue(despues.contains("\"via_sudo_de\": \"ana\""), despues),
                () -> assertTrue(despues.contains("\"rol\": \"admin\""), despues),
                () -> assertFalse(despues.contains(creado.contrasenaTemporal())),
                () -> assertFalse(despues.contains("dueno@rutaluvianos.com"), "correo enmascarado"),
                () -> assertFalse(despues.contains("argon2"), "sin hash"),
                () -> assertFalse(despues.contains("OCULTO"), "no se intento guardar nada secreto"));
    }

    @Test
    @DisplayName("A9 [abuso]: si la auditoria no se puede escribir NO queda ni la cuenta ni el rol (decision 254)")
    void a9_sinAuditoriaNoHayAdmin() {
        int exitosAntes = cuenta("SELECT count(*) FROM identidad.auditoria WHERE accion = 'CREAR_PRIMER_ADMIN' AND resultado = 'ok'");
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION identidad.falla_auditoria_fn() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN IF NEW.accion = 'CREAR_PRIMER_ADMIN' AND NEW.resultado = 'ok' THEN
                    RAISE EXCEPTION 'auditoria caida'; END IF; RETURN NEW; END; $$""");
        jdbc.execute("""
                CREATE TRIGGER falla_auditoria BEFORE INSERT ON identidad.auditoria
                FOR EACH ROW EXECUTE FUNCTION identidad.falla_auditoria_fn()""");

        assertThrows(AuditoriaNoRegistrada.class, () -> crearPrimerAdmin.ejecutar(solicitud("dueno@rutaluvianos.com"), ORIGEN));

        assertAll(
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario"), "sin cuenta"),
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario_rol"), "sin rol"),
                () -> assertEquals(exitosAntes, cuenta("SELECT count(*) FROM identidad.auditoria WHERE accion = 'CREAR_PRIMER_ADMIN' AND resultado = 'ok'"),
                        "ni una fila de exito"));
    }

    @Test
    @DisplayName("A10 [abuso]: si falla DAR EL ROL despues de guardar la cuenta, no queda la cuenta a medias")
    void a10_unFalloAMediasDeshaceTodo() {
        int exitosAntes = cuenta("SELECT count(*) FROM identidad.auditoria WHERE accion = 'CREAR_PRIMER_ADMIN' AND resultado = 'ok'");
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION identidad.falla_rol_fn() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN RAISE EXCEPTION 'rol caido'; END; $$""");
        jdbc.execute("""
                CREATE TRIGGER falla_rol BEFORE INSERT ON identidad.usuario_rol
                FOR EACH ROW EXECUTE FUNCTION identidad.falla_rol_fn()""");

        assertThrows(RuntimeException.class, () -> crearPrimerAdmin.ejecutar(solicitud("dueno@rutaluvianos.com"), ORIGEN));

        assertAll(
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario"), "la cuenta se deshizo"),
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario_rol")),
                () -> assertEquals(exitosAntes, cuenta("SELECT count(*) FROM identidad.auditoria WHERE accion = 'CREAR_PRIMER_ADMIN' AND resultado = 'ok'")));
    }

    // ------------------------------------------------------------------
    // A8: no hay forma de crear un admin por HTTP
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A8: ninguna ruta del servicio crea admins: ni /admin, ni /admins, ni «primer admin» con metodos de escritura")
    void a8_noHayRutaQueCreeAdmins() {
        List<String> sospechosas = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, ?> entrada : rutas.getHandlerMethods().entrySet()) {
            RequestMappingInfo info = entrada.getKey();
            boolean escribe = info.getMethodsCondition().getMethods().stream()
                    .anyMatch(m -> m != RequestMethod.GET && m != RequestMethod.HEAD && m != RequestMethod.OPTIONS);
            for (String patron : info.getPatternValues()) {
                String minusculas = patron.toLowerCase(java.util.Locale.ROOT);
                if (escribe && (minusculas.contains("admin") || minusculas.contains("primer")
                        || minusculas.contains("setup") || minusculas.contains("instal")
                        || minusculas.contains("bootstrap"))) {
                    sospechosas.add(info.getMethodsCondition() + " " + patron);
                }
            }
        }
        assertEquals(List.of(), sospechosas, "una ruta de escritura sobre «admin» podria crear admins");
        assertTrue(contexto.getBeansOfType(ComandoCrearPrimerAdmin.class).isEmpty(),
                "el servidor web normal no trae el comando: solo existe con el argumento explicito");
        assertTrue(contexto.getBeansOfType(ConsolaDelPrimerAdmin.class).isEmpty());
    }

    @Test
    @DisplayName("A8 [abuso]: POST/PUT/PATCH/DELETE a rutas plausibles de admin no crean nada, con y sin sesion")
    void a8_sondasHttpNoCreanAdmins() throws Exception {
        int auditoriasAntes = cuenta("SELECT count(*) FROM identidad.auditoria WHERE accion = 'CREAR_PRIMER_ADMIN'");
        registrarCliente("ana@correo.com");
        // La cuenta esta PENDIENTE: no inicia sesion. Se activa a mano para probar tambien con sesion de cliente.
        jdbc.update("UPDATE identidad.usuario SET estado = 'ACTIVO', correo_verificado_en = now(), telefono_verificado_en = now() WHERE correo = 'ana@correo.com'");
        String clienteToken = leer(login("ana@correo.com", CONTRASENA_CLIENTE).andExpect(status().isOk()).andReturn()).get("token").asText();

        String cuerpo = json.writeValueAsString(Map.of("nombre", "Mal", "apellidos", "Intento", "correo", "malo@x.com",
                "telefono", "7221110000", "contrasena", "una frase muy larga 2026", "rol", "admin"));
        List<String> rutasProbadas = List.of("/v1/admin", "/v1/admins", "/v1/admin/usuarios", "/v1/admin/primer-admin",
                "/v1/usuarios/admin", "/v1/primer-admin", "/v1/setup", "/v1/instalar", "/v1/bootstrap", "/v1/usuarios/yo/admin");
        for (String ruta : rutasProbadas) {
            for (String token : new String[] {null, clienteToken}) {
                for (MockHttpServletRequestBuilder base : List.of(post(ruta), put(ruta), patch(ruta), delete(ruta))) {
                    MockHttpServletRequestBuilder peticion = base.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
                    if (token != null) {
                        peticion = peticion.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
                    }
                    int estado = mvc.perform(peticion).andReturn().getResponse().getStatus();
                    assertTrue(estado >= 400 && estado < 500, "%s respondio %d".formatted(ruta, estado));
                }
            }
        }
        // El registro normal ignora o rechaza el campo «rol»: lo que importa es que nadie sea admin.
        mvc.perform(post("/v1/usuarios").contentType(MediaType.APPLICATION_JSON).content(cuerpo));
        // Un cliente tampoco puede darse el rol por la ruta de roles.
        mvc.perform(post("/v1/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + clienteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("correo", "ana@correo.com", "rol", "admin"))))
                .andExpect(status().is4xxClientError());

        assertEquals(0, admins(), "ninguna sonda creo un admin");
        assertEquals(auditoriasAntes, cuenta("SELECT count(*) FROM identidad.auditoria WHERE accion = 'CREAR_PRIMER_ADMIN'"),
                "ninguna sonda llego al comando");
    }

    // ------------------------------------------------------------------
    // Apoyo
    // ------------------------------------------------------------------

    private void registrarCliente(String correo) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", "Ana");
        campos.put("apellidos", "Prueba");
        campos.put("correo", correo);
        campos.put("telefono", "71000%05d".formatted(++telefonos));
        campos.put("contrasena", CONTRASENA_CLIENTE);
        campos.put("aceptaMarketing", false);
        mvc.perform(post("/v1/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos))).andExpect(status().isCreated());
    }

    private org.springframework.test.web.servlet.ResultActions login(String correo, String contrasena) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", correo);
        campos.put("contrasena", contrasena);
        campos.put("recordarme", false);
        campos.put("dispositivo", "Pruebas del primer admin");
        return mvc.perform(post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)));
    }

    private JsonNode leer(MvcResult resultado) throws Exception {
        return json.readTree(resultado.getResponse().getContentAsByteArray());
    }

    private JsonNode claimsDe(String jwt) throws Exception {
        return json.readTree(Base64.getUrlDecoder().decode(jwt.split("\\.")[1].getBytes(StandardCharsets.UTF_8)));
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
}
