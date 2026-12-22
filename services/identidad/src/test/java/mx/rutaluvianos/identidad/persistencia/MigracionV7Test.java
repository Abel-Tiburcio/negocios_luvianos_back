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
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * V7 (cambio S, docs/83 S6, S14): la base misma rechaza lo que el segundo paso no permite, aunque
 * alguien se salte la aplicación: un secreto TOTP sin cifrar no tiene dónde ir (la columna solo se
 * llena para el método APP y el servicio solo escribe el formato cifrado), un método sin la forma que
 * le toca, un tipo de código desconocido o una vía de sesión inventada.
 */
@Testcontainers(disabledWithoutDocker = true)
class MigracionV7Test {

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
                .schemas("identidad").defaultSchema("identidad")
                .locations("classpath:db/migration").load().migrate();
    }

    @Test
    @DisplayName("La app exige secreto y el correo no puede tenerlo; el estado y la activación van juntos")
    void lasRestriccionesDeSegundoPaso() throws SQLException {
        UUID usuario = insertarUsuario();
        assertAll(
                () -> assertRechaza("chk_segundo_paso_secreto", usuario, "APP", "PENDIENTE", null, false),
                () -> assertRechaza("chk_segundo_paso_secreto", usuario, "CORREO", "PENDIENTE", "v1.x", false),
                () -> assertRechaza("chk_segundo_paso_activado", usuario, "APP", "ACTIVO", "v1.x", false),
                () -> assertRechaza("chk_segundo_paso_activado", usuario, "APP", "PENDIENTE", "v1.x", true),
                () -> assertRechaza("chk_segundo_paso_metodo", usuario, "SMS", "PENDIENTE", null, false),
                () -> assertRechaza("chk_segundo_paso_estado", usuario, "APP", "BORRADO", "v1.x", false));
        try (Connection c = conectar()) {
            insertarSegundoPaso(c, usuario, "APP", "PENDIENTE", "v1.cifrado", false);
            assertEquals(1, contar(c, "SELECT count(*) FROM identidad.segundo_paso WHERE usuario_id = '%s'".formatted(usuario)));
            assertEquals(0, contar(c, "SELECT intentos_fallidos FROM identidad.segundo_paso WHERE usuario_id = '%s'".formatted(usuario)));
            try (ResultSet r = c.createStatement().executeQuery(
                    "SELECT ultimo_paso FROM identidad.segundo_paso WHERE usuario_id = '%s'".formatted(usuario))) {
                assertTrue(r.next());
                assertEquals(-1L, r.getLong(1), "ningún paso usado todavía");
            }
        }
    }

    @Test
    @DisplayName("Una persona tiene un solo segundo paso (la llave primaria es el usuario)")
    void unSoloSegundoPasoPorPersona() throws SQLException {
        UUID usuario = insertarUsuario();
        try (Connection c = conectar()) {
            insertarSegundoPaso(c, usuario, "CORREO", "PENDIENTE", null, false);
            SQLException error = assertThrows(SQLException.class,
                    () -> insertarSegundoPaso(c, usuario, "CORREO", "PENDIENTE", null, false));
            assertEquals("23505", error.getSQLState());
        }
    }

    @Test
    @DisplayName("El código por correo del segundo paso es un tipo válido de codigo_acceso; uno inventado no")
    void tipoDeCodigoNuevo() throws SQLException {
        UUID usuario = insertarUsuario();
        try (Connection c = conectar()) {
            insertarCodigo(c, usuario, "SEGUNDO_PASO");
            SQLException error = assertThrows(SQLException.class, () -> insertarCodigo(c, usuario, "INVENTADO"));
            assertTrue(error.getMessage().contains("chk_codigo_acceso_tipo"), error.getMessage());
        }
    }

    @Test
    @DisplayName("La vía del segundo paso en la sesión solo admite APP, CORREO y RECUPERACION (o nada)")
    void viaDeLaSesion() throws SQLException {
        UUID usuario = insertarUsuario();
        try (Connection c = conectar()) {
            insertarSesion(c, usuario, null);
            insertarSesion(c, usuario, "APP");
            insertarSesion(c, usuario, "CORREO");
            insertarSesion(c, usuario, "RECUPERACION");
            SQLException error = assertThrows(SQLException.class, () -> insertarSesion(c, usuario, "SMS"));
            assertTrue(error.getMessage().contains("chk_sesion_segundo_paso_via"), error.getMessage());
        }
    }

    @Test
    @DisplayName("Al borrar a la persona se van con ella su segundo paso y sus códigos de recuperación")
    void elBorradoEnCascada() throws SQLException {
        UUID usuario = insertarUsuario();
        try (Connection c = conectar()) {
            insertarSegundoPaso(c, usuario, "APP", "PENDIENTE", "v1.cifrado", false);
            try (PreparedStatement p = c.prepareStatement("""
                    INSERT INTO identidad.codigo_recuperacion (id, usuario_id, hash, creado_en) VALUES (?, ?, 'hash', now())""")) {
                p.setObject(1, UUID.randomUUID());
                p.setObject(2, usuario);
                p.executeUpdate();
            }
            c.createStatement().executeUpdate("DELETE FROM identidad.usuario WHERE id = '%s'".formatted(usuario));
            assertEquals(0, contar(c, "SELECT count(*) FROM identidad.segundo_paso WHERE usuario_id = '%s'".formatted(usuario)));
            assertEquals(0, contar(c, "SELECT count(*) FROM identidad.codigo_recuperacion WHERE usuario_id = '%s'".formatted(usuario)));
        }
    }

    // ------------------------------------------------------------------

    private static void assertRechaza(String restriccion, UUID usuario, String metodo, String estado,
            String secreto, boolean activado) {
        SQLException error = assertThrows(SQLException.class, () -> {
            try (Connection c = conectar()) {
                insertarSegundoPaso(c, usuario, metodo, estado, secreto, activado);
            }
        });
        assertTrue(error.getMessage().contains(restriccion), "esperaba %s y fue: %s".formatted(restriccion, error.getMessage()));
    }

    private static void insertarSegundoPaso(Connection c, UUID usuario, String metodo, String estado,
            String secreto, boolean activado) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("""
                INSERT INTO identidad.segundo_paso (usuario_id, metodo, estado, secreto_cifrado, creado_en,
                                                    activado_en, actualizado_en)
                VALUES (?, ?, ?, ?, now(), CASE WHEN ? THEN now() END, now())""")) {
            p.setObject(1, usuario);
            p.setString(2, metodo);
            p.setString(3, estado);
            p.setString(4, secreto);
            p.setBoolean(5, activado);
            p.executeUpdate();
        }
    }

    private static void insertarCodigo(Connection c, UUID usuario, String tipo) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("""
                INSERT INTO identidad.codigo_acceso (id, usuario_id, tipo, hash, expira_en, creado_en)
                VALUES (?, ?, ?, 'hash', now() + interval '10 minutes', now())""")) {
            p.setObject(1, UUID.randomUUID());
            p.setObject(2, usuario);
            p.setString(3, tipo);
            p.executeUpdate();
        }
    }

    private static void insertarSesion(Connection c, UUID usuario, String via) throws SQLException {
        UUID id = UUID.randomUUID();
        try (PreparedStatement p = c.prepareStatement("""
                INSERT INTO identidad.sesion (id, usuario_id, token_hash, dispositivo, creado_en, expira_en,
                                              familia, segundo_paso_via)
                VALUES (?, ?, ?, 'Chrome', now(), now() + interval '12 hours', ?, ?)""")) {
            p.setObject(1, id);
            p.setObject(2, usuario);
            p.setString(3, "hash-%s".formatted(id));
            p.setObject(4, id);
            p.setString(5, via);
            p.executeUpdate();
        }
    }

    private static UUID insertarUsuario() throws SQLException {
        UUID id = UUID.randomUUID();
        try (Connection c = conectar(); PreparedStatement p = c.prepareStatement("""
                INSERT INTO identidad.usuario (id, correo, telefono, nombre, apellidos, estado, creado_en, actualizado_en)
                VALUES (?, ?, ?, 'Ana', 'Prueba', 'PENDIENTE', ?, ?)""")) {
            OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
            p.setObject(1, id);
            p.setString(2, "v7-%s@correo.com".formatted(id));
            p.setString(3, "+52%s".formatted(Math.abs(id.getLeastSignificantBits() % 10_000_000_000L)));
            p.setObject(4, ahora);
            p.setObject(5, ahora);
            p.executeUpdate();
        }
        return id;
    }

    private static int contar(Connection c, String sql) throws SQLException {
        try (ResultSet r = c.createStatement().executeQuery(sql)) {
            r.next();
            return r.getInt(1);
        }
    }

    private static Connection conectar() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
