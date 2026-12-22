package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.postgresql.util.PSQLException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Comprueba la migración {@code V1__identidad.sql} contra un PostgreSQL 16 real,
 * no contra una base falsa (docs/56 §6).
 *
 * <p>Si Docker no responde, Testcontainers salta la clase entera: nunca se
 * reporta como aprobada una prueba que no corrió.</p>
 */
@Testcontainers(disabledWithoutDocker = true)
class MigracionTest {

    private static final String TELEFONO = "+527891234567";

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("rutaluvianos")
                    .withUsername("rutaluvianos")
                    .withPassword("rutaluvianos_dev");

    @BeforeAll
    static void migrar() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                // decision 149: mismo esquema que el plugin de Maven, para que una V2 no caiga en `public`
                .schemas("identidad")
                .defaultSchema("identidad")
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @BeforeEach
    void limpiar() throws SQLException {
        try (Connection conexion = conectar();
             var sentencia = conexion.createStatement()) {
            // Las FK de sesion y codigo_acceso son ON DELETE CASCADE.
            sentencia.execute("TRUNCATE identidad.usuario CASCADE");
        }
    }

    @Test
    @DisplayName("(a) las tablas del esquema identidad existen (V1 a V5)")
    void lasTablasDelEsquemaExisten() throws SQLException {
        Set<String> tablas = new HashSet<>();
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(
                     "SELECT table_name FROM information_schema.tables WHERE table_schema = 'identidad'");
             ResultSet filas = sentencia.executeQuery()) {
            while (filas.next()) {
                tablas.add(filas.getString(1));
            }
        }

        // El historial de Flyway también vive en `identidad` (decisión 149: defaultSchema),
        // así que se compara sin él.
        tablas.remove("flyway_schema_history");

        assertEquals(Set.of("usuario", "sesion", "codigo_acceso", "intento_login", "usuario_rol", "auditoria",
                "segundo_paso", "codigo_recuperacion", "invitacion"), tablas);
    }

    @Test
    @DisplayName("(b) dos usuarios ACTIVO con el mismo teléfono: el segundo es rechazado")
    void dosActivosConElMismoTelefonoChocan() throws SQLException {
        crearActivo("ana@correo.com", TELEFONO);

        afirmarRechazo("23505", "uq_usuario_telefono_activo",
                () -> crearActivo("beto@correo.com", TELEFONO));
    }

    @Test
    @DisplayName("(c) dos usuarios BAJA con el mismo teléfono conviven")
    void dosBajasConElMismoTelefonoConviven() throws SQLException {
        crearBaja("primera@correo.com", TELEFONO);

        assertDoesNotThrow(() -> crearBaja("segunda@correo.com", TELEFONO));

        // Un ACTIVO con el teléfono que dejó libre una baja también entra.
        assertDoesNotThrow(() -> crearActivo("nueva@correo.com", TELEFONO));

        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(
                     "SELECT count(*) FROM identidad.usuario WHERE telefono = ?")) {
            sentencia.setString(1, TELEFONO);
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next());
                assertEquals(3, filas.getInt(1));
            }
        }
    }

    @Test
    @DisplayName("(d) el correo no distingue mayúsculas: ANA@ y ana@ chocan (citext)")
    void elCorreoNoDistingueMayusculas() throws SQLException {
        crearActivo("ANA@correo.com", TELEFONO);

        afirmarRechazo("23505", "uq_usuario_correo",
                () -> crearActivo("ana@correo.com", "+527891234568"));
    }

    @Test
    @DisplayName("(e) un ACTIVO sin verificaciones es rechazado por el CHECK")
    void unActivoSinVerificacionesEsRechazado() {
        afirmarRechazo("23514", "chk_usuario_activo_verificado",
                () -> insertar("activo@correo.com", TELEFONO, "ACTIVO",
                        null, null, null, null, null, null));
    }

    @Test
    @DisplayName("(f) un SUSPENDIDO sin motivo es rechazado por el CHECK")
    void unSuspendidoSinMotivoEsRechazado() {
        afirmarRechazo("23514", "chk_usuario_suspension_coherente",
                () -> insertar("suspendido@correo.com", TELEFONO, "SUSPENDIDO",
                        null, null, Instant.now(), null, null, null));
    }

    @Test
    @DisplayName("(g) una BAJA sin fecha ni motivo es rechazada por el CHECK")
    void unaBajaSinFechaNiMotivoEsRechazada() {
        // El revisor de 5a encontró que quitar este CHECK dejaba las 6 pruebas en verde:
        // el CHECK funcionaba en psql pero nadie lo vigilaba (docs/56 §8.1).
        afirmarRechazo("23514", "chk_usuario_baja_coherente",
                () -> insertar("baja@correo.com", TELEFONO, "BAJA",
                        null, null, null, null, null, null));
    }

    @Test
    @DisplayName("(h) un BLOQUEADO sin motivo es rechazado (decisión 148)")
    void unBloqueadoSinMotivoEsRechazado() {
        afirmarRechazo("23514", "chk_usuario_bloqueo_motivo",
                () -> insertar("bloqueado@correo.com", TELEFONO, "BLOQUEADO",
                        Instant.now(), Instant.now(), null, null, null, null));
    }

    @Test
    @DisplayName("(i) una BAJA con correo pendiente es rechazada (decisión 148)")
    void unaBajaConCorreoPendienteEsRechazada() throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement("""
                     INSERT INTO identidad.usuario (
                         id, correo, telefono, nombre, apellidos, estado,
                         correo_pendiente, baja_en, baja_motivo, creado_en, actualizado_en
                     ) VALUES (?, ?, ?, ?, ?, 'BAJA', ?, ?, ?, ?, ?)
                     """)) {
            Instant ahora = Instant.now();
            sentencia.setObject(1, UUID.randomUUID());
            sentencia.setString(2, "bajaconpendiente@correo.com");
            sentencia.setString(3, TELEFONO);
            sentencia.setString(4, "Persona");
            sentencia.setString(5, "De prueba");
            sentencia.setString(6, "nuevo@correo.com");
            sentencia.setObject(7, fecha(ahora));
            sentencia.setString(8, "baja voluntaria");
            sentencia.setObject(9, fecha(ahora));
            sentencia.setObject(10, fecha(ahora));

            SQLException error = assertThrows(SQLException.class, sentencia::executeUpdate);
            assertEquals("23514", error.getSQLState());
            assertTrue(error.getMessage().contains("chk_usuario_baja_sin_correo_pendiente"),
                    error.getMessage());
        }
    }

    @Test
    @DisplayName("(j) un motivo de solo espacios no cuenta como motivo (simetría de los CHECK)")
    void unMotivoDeSoloEspaciosNoCuenta() {
        // Revisor 5a-bis: bloqueo usaba btrim pero suspensión y baja solo IS NOT NULL.
        // 5b: el bloqueo también se prueba aquí con espacios, para que quitar su btrim
        // tumbe esta prueba y no quede un CHECK sin vigilancia.
        afirmarRechazo("23514", "chk_usuario_baja_coherente",
                () -> insertar("bajaespacios@correo.com", TELEFONO, "BAJA",
                        null, null, null, null, Instant.now(), "   "));

        afirmarRechazo("23514", "chk_usuario_suspension_coherente",
                () -> insertar("suspespacios@correo.com", TELEFONO, "SUSPENDIDO",
                        null, null, Instant.now(), "   ", null, null));

        afirmarRechazo("23514", "chk_usuario_bloqueo_motivo",
                () -> insertarBloqueado("bloqueoespacios@correo.com", "   "));
    }

    @Test
    @DisplayName("(k) la V2 añade version (bigint, NOT NULL, 0) a usuario, sesion y codigo_acceso")
    void laV2AnadeLaVersionDelBloqueoOptimista() throws SQLException {
        // Decisión 158: solo los tres agregados que pueden tener escritura concurrente. La
        // intento_login no lleva versión porque no es un agregado.
        Set<String> conVersion = new HashSet<>();
        Set<String> sinValorPorDefecto = new HashSet<>();
        // flyway_schema_history también vive en `identidad` y tiene su propia columna `version`
        // (varchar): no es parte del modelo.
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement("""
                     SELECT table_name, data_type, is_nullable, column_default
                     FROM information_schema.columns
                     WHERE table_schema = 'identidad' AND column_name = 'version'
                     AND table_name IN ('usuario', 'sesion', 'codigo_acceso')
                     """);
             ResultSet filas = sentencia.executeQuery()) {
            while (filas.next()) {
                conVersion.add(filas.getString("table_name"));
                assertEquals("bigint", filas.getString("data_type"));
                assertEquals("NO", filas.getString("is_nullable"));
                if (!"0".equals(filas.getString("column_default"))) {
                    sinValorPorDefecto.add(filas.getString("table_name"));
                }
            }
        }

        assertAll(
                () -> assertEquals(Set.of("usuario", "sesion", "codigo_acceso"), conVersion),
                () -> assertTrue(sinValorPorDefecto.isEmpty(),
                        "falta DEFAULT 0 en: " + sinValorPorDefecto));
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    private static void crearActivo(String correo, String telefono) throws SQLException {
        Instant ahora = Instant.now();
        insertar(correo, telefono, "ACTIVO", ahora, ahora, null, null, null, null);
    }

    private static void crearBaja(String correo, String telefono) throws SQLException {
        insertar(correo, telefono, "BAJA", null, null, null, null,
                Instant.now(), "baja voluntaria");
    }

    private static void insertar(String correo, String telefono, String estado,
                                 Instant correoVerificadoEn, Instant telefonoVerificadoEn,
                                 Instant suspensionEn, String suspensionMotivo,
                                 Instant bajaEn, String bajaMotivo) throws SQLException {
        String sql = """
                INSERT INTO identidad.usuario (
                    id, correo, telefono, nombre, apellidos, estado,
                    correo_verificado_en, telefono_verificado_en,
                    suspension_en, suspension_motivo, baja_en, baja_motivo,
                    creado_en, actualizado_en
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            Instant ahora = Instant.now();
            sentencia.setObject(1, UUID.randomUUID());
            sentencia.setString(2, correo);
            sentencia.setString(3, telefono);
            sentencia.setString(4, "Persona de prueba");
            sentencia.setString(5, "De apellido prueba");
            sentencia.setString(6, estado);
            sentencia.setObject(7, fecha(correoVerificadoEn));
            sentencia.setObject(8, fecha(telefonoVerificadoEn));
            sentencia.setObject(9, fecha(suspensionEn));
            sentencia.setString(10, suspensionMotivo);
            sentencia.setObject(11, fecha(bajaEn));
            sentencia.setString(12, bajaMotivo);
            sentencia.setObject(13, fecha(ahora));
            sentencia.setObject(14, fecha(ahora));
            sentencia.executeUpdate();
        }
    }

    /** Inserta un BLOQUEADO con el motivo que se quiera probar (la fila exige uno no vacío). */
    private static void insertarBloqueado(String correo, String motivo) throws SQLException {
        String sql = """
                INSERT INTO identidad.usuario (
                    id, correo, telefono, nombre, apellidos, estado,
                    bloqueado_en, bloqueo_motivo, creado_en, actualizado_en
                ) VALUES (?, ?, ?, ?, ?, 'BLOQUEADO', ?, ?, ?, ?)
                """;
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            Instant ahora = Instant.now();
            sentencia.setObject(1, UUID.randomUUID());
            sentencia.setString(2, correo);
            sentencia.setString(3, TELEFONO);
            sentencia.setString(4, "Persona de prueba");
            sentencia.setString(5, "De apellido prueba");
            sentencia.setObject(6, fecha(ahora));
            sentencia.setString(7, motivo);
            sentencia.setObject(8, fecha(ahora));
            sentencia.setObject(9, fecha(ahora));
            sentencia.executeUpdate();
        }
    }

    private static OffsetDateTime fecha(Instant instante) {
        return instante == null ? null : OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
    }

    private static Connection conectar() throws SQLException {
        return DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    /**
     * Comprueba no solo que PostgreSQL rechazó, sino cuál regla lo hizo: un
     * SQLSTATE genérico podría venir de otra restricción y ocultar un error.
     */
    private static void afirmarRechazo(String estadoSql, String restriccion, Executable accion) {
        SQLException error = assertThrows(SQLException.class, accion);
        assertEquals(estadoSql, error.getSQLState(), "SQLSTATE inesperado: " + error.getMessage());

        assertTrue(error instanceof PSQLException,
                "Se esperaba un error de PostgreSQL con nombre de restricción: " + error);
        PSQLException psql = (PSQLException) error;
        assertNotNull(psql.getServerErrorMessage());
        assertEquals(restriccion, psql.getServerErrorMessage().getConstraint());
    }
}
