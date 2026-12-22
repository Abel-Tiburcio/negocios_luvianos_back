package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * V9 (cambio P, docs/85 §4, T1 y T9): las cuentas existentes quedan sin marca (todo igual que antes), la marca
 * temporal nace en {@code false} y la base misma rechaza una temporal que no caduca.
 */
@Testcontainers(disabledWithoutDocker = true)
class MigracionV9Test {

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
    @DisplayName("T9: las columnas existen, la marca es NOT NULL con valor por defecto false y la caducidad admite NULL")
    void columnas() throws SQLException {
        try (Connection c = conexion(); PreparedStatement p = c.prepareStatement("""
                SELECT column_name, is_nullable, column_default FROM information_schema.columns
                WHERE table_schema = 'identidad' AND table_name = 'usuario'
                  AND column_name IN ('contrasena_temporal', 'contrasena_temporal_vence_en')
                ORDER BY column_name""")) {
            ResultSet r = p.executeQuery();
            assertTrue(r.next());
            assertAll(
                    () -> assertEquals("contrasena_temporal", r.getString(1)),
                    () -> assertEquals("NO", r.getString(2)),
                    () -> assertEquals("false", r.getString(3)));
            assertTrue(r.next());
            assertAll(
                    () -> assertEquals("contrasena_temporal_vence_en", r.getString(1)),
                    () -> assertEquals("YES", r.getString(2)));
            assertFalse(r.next());
        }
    }

    @Test
    @DisplayName("T9: una cuenta nueva sin decir nada queda sin marca y sin caducidad")
    void cuentaNuevaSinMarca() throws SQLException {
        UUID id = insertar(null, null);
        try (Connection c = conexion(); PreparedStatement p = c.prepareStatement(
                "SELECT contrasena_temporal, contrasena_temporal_vence_en FROM identidad.usuario WHERE id = ?")) {
            p.setObject(1, id);
            ResultSet r = p.executeQuery();
            assertTrue(r.next());
            assertFalse(r.getBoolean(1));
            assertNull(r.getTimestamp(2));
        }
    }

    @Test
    @DisplayName("T1 [abuso]: la base rechaza una contraseña temporal SIN caducidad (una temporal siempre caduca)")
    void temporalSinCaducidadNoSePuede() throws SQLException {
        SQLException error = assertThrows(SQLException.class, () -> insertar(true, null));
        assertTrue(error.getMessage().contains("ck_usuario_temporal_con_caducidad"), error.getMessage());
    }

    @Test
    @DisplayName("T1: una temporal con caducidad sí se guarda")
    void temporalConCaducidad() throws SQLException {
        UUID id = insertar(true, "now() + interval '7 days'");
        try (Connection c = conexion(); PreparedStatement p = c.prepareStatement(
                "SELECT contrasena_temporal FROM identidad.usuario WHERE id = ?")) {
            p.setObject(1, id);
            ResultSet r = p.executeQuery();
            assertTrue(r.next());
            assertTrue(r.getBoolean(1));
        }
    }

    private UUID insertar(Boolean temporal, String vence) throws SQLException {
        UUID id = UUID.randomUUID();
        String n = id.toString().replace("-", "");
        String columnas = temporal == null ? "" : ", contrasena_temporal, contrasena_temporal_vence_en";
        String valores = temporal == null ? "" : ", " + temporal + ", " + (vence == null ? "NULL" : vence);
        try (Connection c = conexion(); PreparedStatement p = c.prepareStatement("""
                INSERT INTO identidad.usuario (id, nombre, apellidos, correo, telefono, contrasena_hash, estado,
                                               creado_en, actualizado_en%s)
                VALUES (?, 'Ana', 'Prueba', ?, ?, 'hash', 'PENDIENTE', now(), now()%s)""".formatted(columnas, valores))) {
            p.setObject(1, id);
            p.setString(2, n + "@correo.com");
            p.setString(3, "6" + n.substring(0, 9).replaceAll("[a-f]", "1"));
            p.executeUpdate();
        }
        return id;
    }

    private static Connection conexion() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
