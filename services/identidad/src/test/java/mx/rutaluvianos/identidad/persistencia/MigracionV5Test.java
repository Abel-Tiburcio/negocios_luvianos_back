package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * La migracion {@code V5__auditoria.sql} contra un PostgreSQL 16 real (docs/83 §1, U3; decision 253).
 *
 * <p>U3 dice: «alguien intenta {@code UPDATE} o {@code DELETE} en la tabla de auditoria: falla,
 * incluso para el usuario de la aplicacion». Aqui el «usuario de la aplicacion» es el dueno de la
 * tabla (con el que corre Flyway y la aplicacion) y ademas un rol al que se le dan TODOS los
 * permisos: si la defensa fueran solo permisos, estas pruebas pasarian en rojo.</p>
 */
@Testcontainers(disabledWithoutDocker = true)
class MigracionV5Test {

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
                .schemas("identidad")
                .defaultSchema("identidad")
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @Test
    @DisplayName("V5 queda registrada en flyway_schema_history, con éxito")
    void laV5QuedaRegistrada() throws SQLException {
        try (Connection c = conectar(); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("""
                     SELECT description, success FROM identidad.flyway_schema_history WHERE version = '5'
                     """)) {
            assertTrue(r.next(), "no hay V5 en el historial");
            assertAll(
                    () -> assertEquals("auditoria", r.getString("description")),
                    () -> assertTrue(r.getBoolean("success")));
        }
    }

    @Test
    @DisplayName("U3: un UPDATE sobre una fila de auditoria falla y la fila queda intacta")
    void updateFalla() throws SQLException {
        UUID id = insertarFila("ACCION_ORIGINAL");

        SQLException error = assertThrows(SQLException.class,
                () -> ejecutar(conectar(), "UPDATE identidad.auditoria SET accion = 'ALTERADA' WHERE id = '%s'".formatted(id)));

        assertTrue(error.getMessage().contains("inmutable"), error.getMessage());
        assertEquals("ACCION_ORIGINAL", accionDe(id));
    }

    @Test
    @DisplayName("U3: un DELETE sobre una fila de auditoria falla y la fila sigue ahi")
    void deleteFalla() throws SQLException {
        UUID id = insertarFila("NO_SE_BORRA");

        SQLException error = assertThrows(SQLException.class,
                () -> ejecutar(conectar(), "DELETE FROM identidad.auditoria WHERE id = '%s'".formatted(id)));

        assertTrue(error.getMessage().contains("inmutable"), error.getMessage());
        assertEquals("NO_SE_BORRA", accionDe(id));
    }

    @Test
    @DisplayName("U3: vaciar la tabla con TRUNCATE tambien falla (no es un atajo para borrar)")
    void truncateFalla() throws SQLException {
        UUID id = insertarFila("NO_SE_VACIA");

        assertThrows(SQLException.class, () -> ejecutar(conectar(), "TRUNCATE identidad.auditoria"));

        assertEquals("NO_SE_VACIA", accionDe(id));
    }

    @Test
    @DisplayName("U3: aunque a un rol se le den TODOS los permisos, UPDATE y DELETE siguen fallando")
    void fallaAunqueTengaPermisos() throws SQLException {
        UUID id = insertarFila("CON_PERMISOS");
        try (Connection admin = conectar(); Statement s = admin.createStatement()) {
            s.execute("DROP ROLE IF EXISTS app_con_todo");
            s.execute("CREATE ROLE app_con_todo LOGIN PASSWORD 'cambiar_en_produccion'");
            s.execute("GRANT USAGE ON SCHEMA identidad TO app_con_todo");
            s.execute("GRANT ALL ON identidad.auditoria TO app_con_todo");
        }

        try (Connection app = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), "app_con_todo", "cambiar_en_produccion")) {
            assertThrows(SQLException.class, () -> ejecutar(app,
                    "UPDATE identidad.auditoria SET accion = 'X' WHERE id = '%s'".formatted(id)));
            assertThrows(SQLException.class, () -> ejecutar(app,
                    "DELETE FROM identidad.auditoria WHERE id = '%s'".formatted(id)));
        }
        assertEquals("CON_PERMISOS", accionDe(id));
    }

    @Test
    @DisplayName("INSERT si se puede: la auditoria solo se agrega")
    void insertFunciona() throws SQLException {
        UUID id = insertarFila("SE_AGREGA");
        assertEquals("SE_AGREGA", accionDe(id));
    }

    @Test
    @DisplayName("la base rechaza un resultado, un origen o un permiso a medias fuera del catalogo")
    void checksDeLaTabla() {
        assertThrows(SQLException.class, () -> ejecutar(conectar(), insertSql("'raro'", "'web'", "NULL", "NULL")));
        assertThrows(SQLException.class, () -> ejecutar(conectar(), insertSql("'ok'", "'telepatia'", "NULL", "NULL")));
        assertThrows(SQLException.class, () -> ejecutar(conectar(), insertSql("'ok'", "'web'", "'rol'", "NULL")));
    }

    // ------------------------------------------------------------------

    private static String insertSql(String resultado, String origen, String permisoTipo, String permisoRef) {
        return """
                INSERT INTO identidad.auditoria (id, accion, entidad, resultado, origen,
                                                 permiso_tipo, permiso_ref, creado_en)
                VALUES ('%s', 'A', 'e', %s, %s, %s, %s, now())
                """.formatted(UUID.randomUUID(), resultado, origen, permisoTipo, permisoRef);
    }

    private static UUID insertarFila(String accion) throws SQLException {
        UUID id = UUID.randomUUID();
        try (Connection c = conectar();
             PreparedStatement p = c.prepareStatement("""
                     INSERT INTO identidad.auditoria (id, accion, entidad, resultado, origen, creado_en)
                     VALUES (?, ?, 'prueba', 'ok', 'sistema', now())
                     """)) {
            p.setObject(1, id);
            p.setString(2, accion);
            p.executeUpdate();
        }
        return id;
    }

    private static String accionDe(UUID id) throws SQLException {
        try (Connection c = conectar();
             PreparedStatement p = c.prepareStatement("SELECT accion FROM identidad.auditoria WHERE id = ?")) {
            p.setObject(1, id);
            try (ResultSet r = p.executeQuery()) {
                assertTrue(r.next(), "la fila ya no existe");
                return r.getString(1);
            }
        }
    }

    private static void ejecutar(Connection conexion, String sql) throws SQLException {
        try (Connection c = conexion; Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    private static Connection conectar() throws SQLException {
        return DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
