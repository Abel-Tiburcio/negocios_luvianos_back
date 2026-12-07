package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.domain.valor.Correo;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.IntentoLoginFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio.RepositorioIntentosLoginJpa;

/**
 * Pruebas del adaptador de intentos de entrada contra un PostgreSQL 16 real (docs/56 sección 6,
 * entrega 5c).
 *
 * <p>La regla que se protege aqui es de seguridad: se cuenta <strong>por correo + IP</strong>, para
 * que un atacante desde otra IP no pueda frenar a la persona legitima (docs/55 seccion 3). Una IP
 * nula o vacia cuenta solo por correo, y una entrada buena reinicia la cuenta de fallos viejos.</p>
 */
@SpringBootTest(classes = IntentoLoginRepositorioTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class IntentoLoginRepositorioTest {

    private static final Instant AHORA = Instant.parse("2026-05-01T10:00:00.123456Z");
    private static final String CORREO = "ana@correo.com";
    private static final String IP = "203.0.113.25";
    private static final String OTRA_IP = "198.51.100.9";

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
        registro.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registro.add("spring.jpa.open-in-view", () -> "false");
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = IntentoLoginFila.class)
    @Import(RepositorioIntentosLoginJpa.class)
    static class ConfiguracionDePrueba {
    }

    @Autowired
    private RepositorioIntentosLoginJpa repositorio;

    @BeforeEach
    void limpiar() throws SQLException {
        try (Connection conexion = conectar();
             var sentencia = conexion.createStatement()) {
            sentencia.execute("TRUNCATE identidad.intento_login");
        }
    }

    @Test
    @DisplayName("cuenta los fallos de ese correo y esa IP, y los de otra IP no cuentan")
    void cuentaPorCorreoEIp() {
        repositorio.registrar(CORREO, IP, false, AHORA.minus(Duration.ofMinutes(30)));
        repositorio.registrar(CORREO, IP, false, AHORA.minus(Duration.ofMinutes(20)));
        repositorio.registrar(CORREO, OTRA_IP, false, AHORA.minus(Duration.ofMinutes(10)));

        assertAll(
                () -> assertEquals(2, repositorio.contarFallidos(
                        CORREO, IP, AHORA.minus(Duration.ofHours(1)))),
                () -> assertEquals(1, repositorio.contarFallidos(
                        CORREO, OTRA_IP, AHORA.minus(Duration.ofHours(1)))),
                // Un tercer origen no hereda los fallos de los otros dos.
                () -> assertEquals(0, repositorio.contarFallidos(
                        CORREO, "192.0.2.77", AHORA.minus(Duration.ofHours(1)))));
    }

    @Test
    @DisplayName("una IP nula o vacía cuenta solo por correo")
    void unaIpNulaCuentaSoloPorCorreo() {
        repositorio.registrar(CORREO, IP, false, AHORA.minus(Duration.ofMinutes(30)));
        repositorio.registrar(CORREO, null, false, AHORA.minus(Duration.ofMinutes(20)));
        repositorio.registrar(CORREO, "", false, AHORA.minus(Duration.ofMinutes(10)));
        repositorio.registrar("otra@correo.com", IP, false, AHORA.minus(Duration.ofMinutes(5)));

        assertAll(
                () -> assertEquals(3, repositorio.contarFallidos(
                        CORREO, null, AHORA.minus(Duration.ofHours(1)))),
                () -> assertEquals(3, repositorio.contarFallidos(
                        CORREO, "", AHORA.minus(Duration.ofHours(1)))));
    }

    @Test
    @DisplayName("el correo se compara sin distinguir mayúsculas (citext)")
    void elCorreoNoDistingueMayusculas() {
        repositorio.registrar("Ana@Correo.com", IP, false, AHORA.minus(Duration.ofMinutes(5)));

        assertEquals(1, repositorio.contarFallidos(
                "ana@correo.com", IP, AHORA.minus(Duration.ofHours(1))));
    }

    @Test
    @DisplayName("un intento exitoso se guarda y no cuenta como fallo")
    void elExitoSeGuarda() throws SQLException {
        repositorio.registrar(CORREO, IP, true, AHORA.minus(Duration.ofMinutes(5)));

        assertAll(
                () -> assertEquals(1, contar("SELECT count(*) FROM identidad.intento_login WHERE exito = true")),
                () -> assertEquals(0, repositorio.contarFallidos(
                        CORREO, IP, AHORA.minus(Duration.ofHours(1)))));
    }

    @Test
    @DisplayName("una entrada buena no arrastra los fallos anteriores")
    void unExitoReiniciaLaCuenta() {
        repositorio.registrar(CORREO, IP, false, AHORA.minus(Duration.ofMinutes(50)));
        repositorio.registrar(CORREO, IP, false, AHORA.minus(Duration.ofMinutes(45)));
        repositorio.registrar(CORREO, IP, false, AHORA.minus(Duration.ofMinutes(40)));
        repositorio.registrar(CORREO, IP, true, AHORA.minus(Duration.ofMinutes(30)));
        repositorio.registrar(CORREO, IP, false, AHORA.minus(Duration.ofMinutes(10)));
        repositorio.registrar(CORREO, IP, false, AHORA.minus(Duration.ofMinutes(5)));

        assertEquals(2, repositorio.contarFallidos(
                CORREO, IP, AHORA.minus(Duration.ofHours(1))));
    }

    @Test
    @DisplayName("la tabla no tiene FK: se anotan intentos de correos que no existen")
    void seRegistraUnCorreoSinCuenta() throws SQLException {
        repositorio.registrar("no.existe@correo.com", IP, false, AHORA);

        assertAll(
                () -> assertEquals(1, contar(
                        "SELECT count(*) FROM identidad.intento_login")),
                () -> assertEquals(1, repositorio.contarFallidos(
                        "no.existe@correo.com", IP, AHORA.minus(Duration.ofHours(1)))));
    }

    @Test
    @DisplayName("creado_en del intento viaja truncado a microsegundos (decisión 157)")
    void elCreadoEnSeGuardaTruncado() throws SQLException {
        // .123456789 se trunca, no se redondea a .123457.
        Instant conNanosegundos = Instant.parse("2026-05-01T10:00:00.123456789Z");

        repositorio.registrar(CORREO, IP, false, conNanosegundos);

        assertEquals(Instant.parse("2026-05-01T10:00:00.123456Z"),
                unicoInstant("SELECT creado_en FROM identidad.intento_login"));
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    private static int contar(String sql) throws SQLException {
        try (Connection conexion = conectar();
             var sentencia = conexion.createStatement();
             ResultSet filas = sentencia.executeQuery(sql)) {
            filas.next();
            return filas.getInt(1);
        }
    }

    private static Connection conectar() throws SQLException {
        return DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static Instant unicoInstant(String sql) throws SQLException {
        try (Connection conexion = conectar();
             var sentencia = conexion.createStatement();
             ResultSet filas = sentencia.executeQuery(sql)) {
            assertTrue(filas.next(), "La consulta no devolvió filas: " + sql);
            return filas.getObject(1, java.time.OffsetDateTime.class).toInstant();
        }
    }
}
