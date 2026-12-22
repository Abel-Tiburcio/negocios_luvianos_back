package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.AuditoriaFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio.RegistroDeAuditoriaJpa;
import mx.rutaluvianos.identidad.adapter.out.transaccion.TransaccionSpring;
import mx.rutaluvianos.identidad.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaNoRegistrada;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditadaTransaccional;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.PermisoUsado;

/**
 * U1, U2, U4 y U5 de docs/83 §1 contra un PostgreSQL 16 real, con las transacciones de Spring de
 * verdad (decisiones 253 y 254). U3 (UPDATE/DELETE) esta en {@link MigracionV5Test}.
 *
 * <p>La «operacion sensible» de estas pruebas es un INSERT en una tabla de prueba
 * ({@code prueba_operacion}, creada solo en el contenedor de la prueba): si la operacion se
 * deshace o no se ve a simple vista consultando esa tabla.</p>
 */
@SpringBootTest(classes = AuditoriaTransaccionalTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class AuditoriaTransaccionalTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00.123456Z");
    private static final UUID NEGOCIO = UUID.fromString("11111111-2222-3333-4444-555555555555");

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
        // El esquema lo manda Flyway; Hibernate solo valida que la fila coincida con la tabla.
        registro.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registro.add("spring.jpa.open-in-view", () -> "false");
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = AuditoriaFila.class)
    @Import({RegistroDeAuditoriaJpa.class, TransaccionSpring.class})
    static class ConfiguracionDePrueba {
        @Bean
        OperacionAuditada operacionAuditada(Transaccion transaccion, RegistroDeAuditoria auditoria) {
            return new OperacionAuditadaTransaccional(transaccion, auditoria);
        }
    }

    @Autowired
    private OperacionAuditada operacionAuditada;

    @Autowired
    private RegistroDeAuditoria registro;

    @Autowired
    private JdbcTemplate jdbc;

    /** La tabla de la operacion de prueba NO es de la aplicacion; se crea cuando Flyway ya migro. */
    @BeforeEach
    void tablaDeLaOperacion() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS identidad.prueba_operacion (marca text PRIMARY KEY)");
    }

    /** La operacion sensible de mentira: escribe una marca en la base. */
    private String operar(String marca) {
        jdbc.update("INSERT INTO identidad.prueba_operacion (marca) VALUES (?)", marca);
        return marca;
    }

    private static EventoDeAuditoria evento(String accion, ResultadoDeAuditoria resultado) {
        return EventoDeAuditoria.nuevo(accion, "usuario_rol", resultado, OrigenDeAuditoria.WEB, AHORA);
    }

    private int marcas(String marca) {
        return jdbc.queryForObject("SELECT count(*) FROM identidad.prueba_operacion WHERE marca = ?",
                Integer.class, marca);
    }

    private List<Map<String, Object>> filas(String accion) {
        return jdbc.queryForList("""
                SELECT usuario_id, accion, entidad, entidad_id, negocio_id, permiso_tipo, permiso_ref,
                       resultado, origen, host(ip) AS ip, user_agent,
                       datos_antes::text AS antes, datos_despues::text AS despues, creado_en
                FROM identidad.auditoria WHERE accion = ?
                """, accion);
    }

    // ------------------------------------------------------------------

    @Test
    @DisplayName("U1: una operacion que sale bien deja UNA fila con quien, que, sobre que, cuando y desde donde")
    void u1_exitoDejaUnaFilaCompleta() {
        String accion = "U1_%s".formatted(UUID.randomUUID());
        String marca = "u1-%s".formatted(UUID.randomUUID());
        UUID quien = UUID.randomUUID();
        UUID sobre = UUID.randomUUID();

        operacionAuditada.ejecutar(
                () -> operar(marca),
                r -> evento(accion, ResultadoDeAuditoria.OK)
                        .porUsuario(quien).sobre(sobre).delNegocio(NEGOCIO)
                        .conPermiso(new PermisoUsado("rol", "dueno"))
                        .desde("189.10.20.30", "Mozilla/5.0")
                        .conDatos(Map.of("rol", "empleado"), Map.of("rol", "encargado")),
                rechazo -> evento(accion, ResultadoDeAuditoria.NEGADO));

        assertEquals(1, marcas(marca), "la operacion se hizo");
        List<Map<String, Object>> filas = filas(accion);
        assertEquals(1, filas.size(), "exactamente una fila de auditoria");
        Map<String, Object> fila = filas.getFirst();
        assertAll(
                () -> assertEquals(quien, fila.get("usuario_id")),
                () -> assertEquals("usuario_rol", fila.get("entidad")),
                () -> assertEquals(sobre, fila.get("entidad_id")),
                () -> assertEquals(NEGOCIO, fila.get("negocio_id")),
                () -> assertEquals("rol", fila.get("permiso_tipo")),
                () -> assertEquals("dueno", fila.get("permiso_ref")),
                () -> assertEquals("ok", fila.get("resultado")),
                () -> assertEquals("web", fila.get("origen")),
                () -> assertEquals("189.10.20.30", fila.get("ip")),
                () -> assertEquals("Mozilla/5.0", fila.get("user_agent")),
                () -> assertTrue(fila.get("antes").toString().contains("empleado")),
                () -> assertTrue(fila.get("despues").toString().contains("encargado")),
                () -> assertTrue(fila.get("creado_en") != null));
    }

    @Test
    @DisplayName("U2: un rechazo del dominio no hace la operacion pero SI deja una fila con resultado negado")
    void u2_rechazoDejaFilaNegado() {
        String accion = "U2_%s".formatted(UUID.randomUUID());
        String marca = "u2-%s".formatted(UUID.randomUUID());
        UUID intruso = UUID.randomUUID();

        assertThrows(CodigoInvalido.class, () -> operacionAuditada.ejecutar(
                () -> {
                    operar(marca);
                    throw new CodigoInvalido();
                },
                r -> evento(accion, ResultadoDeAuditoria.OK),
                rechazo -> evento(accion, ResultadoDeAuditoria.NEGADO).porUsuario(intruso)));

        assertEquals(0, marcas(marca), "la operacion rechazada no deja nada");
        List<Map<String, Object>> filas = filas(accion);
        assertEquals(1, filas.size(), "el rechazo tambien deja rastro");
        assertEquals("negado", filas.getFirst().get("resultado"));
        assertEquals(intruso, filas.getFirst().get("usuario_id"));
    }

    @Test
    @DisplayName("U4: lo que llega a la base no contiene la contrasena, el token ni el codigo, ni completos ni a medias")
    void u4_laFilaNoTieneSecretos() {
        String accion = "U4_%s".formatted(UUID.randomUUID());

        operacionAuditada.ejecutar(
                () -> operar("u4-%s".formatted(UUID.randomUUID())),
                r -> evento(accion, ResultadoDeAuditoria.OK).conDatos(
                        Map.of("nombre", "Ana", "contrasena", "Hunter2-secreta"),
                        Map.of("refresco", "tok-opaco-98765", "codigo", "424242",
                                "anidado", Map.of("password", "otra-clave-555"))),
                rechazo -> evento(accion, ResultadoDeAuditoria.NEGADO));

        String filaEntera = jdbc.queryForObject(
                "SELECT a::text FROM identidad.auditoria a WHERE accion = ?", String.class, accion);
        for (String secreto : List.of("Hunter2", "secreta", "tok-opaco", "98765", "424242", "otra-clave", "555")) {
            assertFalse(filaEntera.contains(secreto), "se filtro «%s» en: %s".formatted(secreto, filaEntera));
        }
        assertTrue(filaEntera.contains("Ana"), "lo que no es secreto si se guarda");
    }

    @Test
    @DisplayName("U5: si falla escribir la auditoria (error real de la base), la operacion se cancela por completo")
    void u5_fallaLaAuditoriaSeCancelaLaOperacion() throws SQLException {
        String accion = "U5_FALLA_%s".formatted(UUID.randomUUID());
        String marca = "u5-%s".formatted(UUID.randomUUID());
        provocarFalloDeAuditoriaPara(accion);
        try {
            assertThrows(AuditoriaNoRegistrada.class, () -> operacionAuditada.ejecutar(
                    () -> operar(marca),
                    r -> evento(accion, ResultadoDeAuditoria.OK),
                    rechazo -> evento(accion, ResultadoDeAuditoria.NEGADO)));
        } finally {
            quitarFalloDeAuditoria();
        }

        assertEquals(0, marcas(marca), "sin rastro no hay operacion: la escritura se deshizo");
        assertEquals(0, filas(accion).size());
    }

    @Test
    @DisplayName("U5: el mismo caso SIN fallo de auditoria si deja operacion y fila (control: el fallo es lo que cancela)")
    void u5_controlSinFalloTodoSeConfirma() {
        String accion = "U5_OK_%s".formatted(UUID.randomUUID());
        String marca = "u5ok-%s".formatted(UUID.randomUUID());

        operacionAuditada.ejecutar(
                () -> operar(marca),
                r -> evento(accion, ResultadoDeAuditoria.OK),
                rechazo -> evento(accion, ResultadoDeAuditoria.NEGADO));

        assertEquals(1, marcas(marca));
        assertEquals(1, filas(accion).size());
    }

    @Test
    @DisplayName("U5: registrar sin una transaccion abierta falla: no existe una auditoria «suelta»")
    void u5_noSeAudita_fueraDeUnaTransaccion() {
        String accion = "U5_SUELTA_%s".formatted(UUID.randomUUID());

        assertThrows(RuntimeException.class, () -> registro.registrar(evento(accion, ResultadoDeAuditoria.OK)));

        assertEquals(0, filas(accion).size());
    }

    @Test
    @DisplayName("H-2: AuditoriaNoRegistrada no encadena la causa ni deja ningun valor de la fila en su mensaje")
    void h2_elErrorNoTraeLaFila() throws SQLException {
        String accion = "H2_%s".formatted(UUID.randomUUID());
        provocarFalloQueVuelcaLaFila(accion);
        AuditoriaNoRegistrada error;
        try {
            error = assertThrows(AuditoriaNoRegistrada.class, () -> operacionAuditada.ejecutar(
                    () -> operar("h2-%s".formatted(UUID.randomUUID())),
                    r -> evento(accion, ResultadoDeAuditoria.OK)
                            .desde("203.0.113.77", "AgenteRaro/9.9-MARCA-UA")
                            .conDatos(null, Map.of("nota", "MARCA-DATOS-DESPUES")),
                    rechazo -> evento(accion, ResultadoDeAuditoria.NEGADO)));
        } finally {
            quitarFalloDeAuditoria();
        }

        assertEquals(null, error.getCause(), "la causa original trae la fila: no se encadena");
        assertEquals(0, error.getSuppressed().length);
        assertTrue(error.getMessage().contains("SQLState"), error.getMessage());
        for (Throwable t = error; t != null; t = t.getCause()) {
            String texto = "%s %s".formatted(t, t.getMessage());
            for (String valor : List.of("203.0.113.77", "MARCA-UA", "MARCA-DATOS-DESPUES", "fila volcada")) {
                assertFalse(texto.contains(valor), "se filtro «%s» en: %s".formatted(valor, texto));
            }
        }
    }

    @Test
    @DisplayName("R-3: ante un CHECK violado, Hibernate NO imprime en el log la fila fallida (ip, user_agent, datos)")
    void r3_elLogDeHibernateNoImprimeLaFila() throws SQLException {
        String accion = "R3_%s".formatted(UUID.randomUUID());
        try (Connection c = conectar(); Statement st = c.createStatement()) {
            // CHECK de prueba: es lo que produce el «DETAIL: Failing row contains (...)» del driver.
            st.execute("ALTER TABLE identidad.auditoria ADD CONSTRAINT prueba_check_r3 CHECK (accion NOT LIKE 'R3_%')");
        }
        ch.qos.logback.classic.Logger logger = (ch.qos.logback.classic.Logger)
                org.slf4j.LoggerFactory.getLogger("org.hibernate.engine.jdbc.spi.SqlExceptionHelper");
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> capturador =
                new ch.qos.logback.core.read.ListAppender<>();
        capturador.start();
        logger.addAppender(capturador);
        try {
            assertThrows(AuditoriaNoRegistrada.class, () -> operacionAuditada.ejecutar(
                    () -> operar("r3-%s".formatted(UUID.randomUUID())),
                    r -> evento(accion, ResultadoDeAuditoria.OK)
                            .desde("198.51.100.44", "AgenteR3/1.0-MARCA-UA")
                            .conDatos(null, Map.of("nota", "MARCA-DATOS-R3")),
                    rechazo -> evento(accion, ResultadoDeAuditoria.NEGADO)));
        } finally {
            logger.detachAppender(capturador);
            try (Connection c = conectar(); Statement st = c.createStatement()) {
                st.execute("ALTER TABLE identidad.auditoria DROP CONSTRAINT prueba_check_r3");
            }
        }

        for (var evento : capturador.list) {
            String texto = "%s %s".formatted(evento.getFormattedMessage(), evento.getThrowableProxy());
            for (String valor : List.of("198.51.100.44", "MARCA-UA", "MARCA-DATOS-R3", "Failing row")) {
                assertFalse(texto.contains(valor), "Hibernate imprimio «%s»: %s".formatted(valor, texto));
            }
        }
    }

    @Autowired
    private PlatformTransactionManager gestor;

    @Test
    @DisplayName("H-5: si quien llama YA trae una transaccion abierta, el rechazo se revierte y la fila negado NO queda (limite documentado)")
    void h5_conTransaccionAjenaLaFilaNegadoSePierde() {
        String accion = "H5_%s".formatted(UUID.randomUUID());
        TransactionTemplate externa = new TransactionTemplate(gestor);

        assertThrows(CodigoInvalido.class, () -> externa.execute(estado -> operacionAuditada.ejecutar(
                () -> {
                    throw new CodigoInvalido();
                },
                r -> evento(accion, ResultadoDeAuditoria.OK),
                rechazo -> evento(accion, ResultadoDeAuditoria.NEGADO))));

        assertEquals(0, filas(accion).size(),
                "con transaccion ajena la fila negado se pierde: por eso el llamador no debe traer una");
    }

    // ------------------------------------------------------------------

    /** Como el fallo anterior, pero el mensaje de la base vuelca la fila entera (lo que hace un CHECK real). */
    private static void provocarFalloQueVuelcaLaFila(String accion) throws SQLException {
        try (Connection c = conectar(); Statement s = c.createStatement()) {
            s.execute("""
                    CREATE OR REPLACE FUNCTION identidad.prueba_falla_auditoria() RETURNS trigger
                    LANGUAGE plpgsql AS $$
                    BEGIN
                        IF NEW.accion = '%s' THEN
                            RAISE EXCEPTION 'fila volcada: %%', NEW;
                        END IF;
                        RETURN NEW;
                    END;
                    $$
                    """.formatted(accion));
            s.execute("""
                    CREATE TRIGGER prueba_falla_auditoria BEFORE INSERT ON identidad.auditoria
                    FOR EACH ROW EXECUTE FUNCTION identidad.prueba_falla_auditoria()
                    """);
        }
    }

    /** Un trigger de prueba que hace fallar el INSERT de una accion concreta, como un fallo real de la base. */
    private static void provocarFalloDeAuditoriaPara(String accion) throws SQLException {
        try (Connection c = conectar(); Statement s = c.createStatement()) {
            s.execute("""
                    CREATE OR REPLACE FUNCTION identidad.prueba_falla_auditoria() RETURNS trigger
                    LANGUAGE plpgsql AS $$
                    BEGIN
                        IF NEW.accion = '%s' THEN
                            RAISE EXCEPTION 'fallo provocado por la prueba';
                        END IF;
                        RETURN NEW;
                    END;
                    $$
                    """.formatted(accion));
            s.execute("""
                    CREATE TRIGGER prueba_falla_auditoria BEFORE INSERT ON identidad.auditoria
                    FOR EACH ROW EXECUTE FUNCTION identidad.prueba_falla_auditoria()
                    """);
        }
    }

    private static void quitarFalloDeAuditoria() throws SQLException {
        try (Connection c = conectar(); Statement s = c.createStatement()) {
            s.execute("DROP TRIGGER IF EXISTS prueba_falla_auditoria ON identidad.auditoria");
            s.execute("DROP FUNCTION IF EXISTS identidad.prueba_falla_auditoria()");
        }
    }

    private static Connection conectar() throws SQLException {
        return DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
