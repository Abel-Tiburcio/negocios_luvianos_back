package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.Instant;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * La migración {@code V3__refresco_rotativo.sql} (docs/71 §2.4) contra un PostgreSQL 16 real.
 *
 * <p><strong>El orden importa:</strong> las filas de {@code sesion} que ya existían no pueden
 * quedarse con {@code familia} nula, porque la columna es {@code NOT NULL} y Hibernate valida el
 * esquema al arrancar. Por eso se migra hasta V2, se inserta una sesión «vieja» sin familia y solo
 * entonces se aplica V3: se comprueba que el relleno deja {@code familia = id} y que después
 * {@code reemplazada_por} nace nula.</p>
 *
 * <p>Si Docker no responde, la clase se salta y no se reporta como aprobada.</p>
 */
@Testcontainers(disabledWithoutDocker = true)
class MigracionV3Test {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("rutaluvianos")
                    .withUsername("rutaluvianos")
                    .withPassword("rutaluvianos_dev");

    @Test
    @DisplayName("V3 rellena familia = id en las filas existentes y añade reemplazada_por e índice")
    void laV3RellenaLaFamiliaDeLasFilasExistentes() throws SQLException {
        flyway(MigrationVersion.fromVersion("2")).migrate();

        UUID usuarioId = UUID.randomUUID();
        UUID sesionId = UUID.randomUUID();
        try (Connection conexion = conectar()) {
            try (PreparedStatement usuario = conexion.prepareStatement("""
                    INSERT INTO identidad.usuario (
                        id, correo, telefono, nombre, apellidos, estado, creado_en, actualizado_en
                    ) VALUES (?, ?, ?, 'Vieja', 'Sin familia', 'PENDIENTE', ?, ?)
                    """)) {
                OffsetDateTime ahora = OffsetDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
                usuario.setObject(1, usuarioId);
                usuario.setString(2, "v3-" + usuarioId + "@correo.com");
                usuario.setString(3, "+52" + usuarioId.toString().substring(0, 10)
                        .replaceAll("[^0-9]", "0"));
                usuario.setObject(4, ahora);
                usuario.setObject(5, ahora);
                usuario.executeUpdate();
            }
            try (PreparedStatement sesion = conexion.prepareStatement("""
                    INSERT INTO identidad.sesion (
                        id, usuario_id, token_hash, dispositivo, creado_en, expira_en
                    ) VALUES (?, ?, 'hash-anterior-a-v3', 'Chrome', ?, ?)
                    """)) {
                OffsetDateTime ahora = OffsetDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
                sesion.setObject(1, sesionId);
                sesion.setObject(2, usuarioId);
                sesion.setObject(3, ahora);
                sesion.setObject(4, ahora.plusHours(12));
                sesion.executeUpdate();
            }
        }

        flyway(null).migrate();

        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement("""
                     SELECT familia, reemplazada_por
                     FROM identidad.sesion WHERE id = ?
                     """);
             PreparedStatement columnas = conexion.prepareStatement("""
                     SELECT column_name, data_type, is_nullable
                     FROM information_schema.columns
                     WHERE table_schema = 'identidad' AND table_name = 'sesion'
                     AND column_name IN ('familia', 'reemplazada_por')
                     """);
             PreparedStatement indices = conexion.prepareStatement("""
                     SELECT indexname FROM pg_indexes
                     WHERE schemaname = 'identidad' AND tablename = 'sesion'
                     AND indexname = 'idx_sesion_familia'
                     """)) {

            sentencia.setObject(1, sesionId);
            try (ResultSet fila = sentencia.executeQuery()) {
                fila.next();
                assertAll(
                        () -> assertEquals(sesionId, fila.getObject("familia"),
                                "la fila vieja es su propia familia"),
                        () -> assertNull(fila.getObject("reemplazada_por"),
                                "nadie la ha rotado todavía"));
            }

            try (ResultSet fila = columnas.executeQuery()) {
                int vistas = 0;
                while (fila.next()) {
                    vistas++;
                    String nombre = fila.getString("column_name");
                    assertEquals("uuid", fila.getString("data_type"), nombre);
                    if ("familia".equals(nombre)) {
                        assertEquals("NO", fila.getString("is_nullable"),
                                "familia no puede quedar nula");
                    } else {
                        assertEquals("YES", fila.getString("is_nullable"),
                                "reemplazada_por nace nula");
                    }
                }
                assertEquals(2, vistas, "faltan las dos columnas de la V3");
            }

            try (ResultSet fila = indices.executeQuery()) {
                assertTrue(fila.next(), "falta idx_sesion_familia");
            }
        }
    }

    private static Flyway flyway(MigrationVersion hasta) {
        var configuracion = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas("identidad")
                .defaultSchema("identidad")
                .locations("classpath:db/migration");
        if (hasta != null) {
            configuracion.target(hasta);
        }
        return configuracion.load();
    }

    private static Connection conectar() throws SQLException {
        return DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
