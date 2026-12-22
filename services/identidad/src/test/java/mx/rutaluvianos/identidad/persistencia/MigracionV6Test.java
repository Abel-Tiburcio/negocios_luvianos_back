package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * J13 (docs/83 §2, decisión 255): al pasar a RS256 se cierran TODAS las sesiones abiertas.
 *
 * <p>Se migra hasta V5 (el esquema de antes del cambio), se crean sesiones abiertas, una ya revocada y
 * una vencida sin revocar, y solo entonces se aplica V6. Se comprueba contra un PostgreSQL 16 real
 * que ninguna queda abierta, que la que ya estaba revocada conserva su fecha original (la migración
 * no reescribe la historia) y que queda una fila de auditoría con el conteo y sin datos sensibles.
 * Si la V6 dejara una sesión abierta, un refresco de antes del cambio seguiría pudiendo pedir un
 * acceso RS256.</p>
 */
@Testcontainers(disabledWithoutDocker = true)
class MigracionV6Test {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("rutaluvianos")
                    .withUsername("rutaluvianos")
                    .withPassword("rutaluvianos_dev");

    @Test
    @DisplayName("J13: la V6 revoca todos los refrescos abiertos, respeta los ya revocados y audita el cierre")
    void laV6CierraTodasLasSesionesAbiertas() throws SQLException {
        flyway(MigrationVersion.fromVersion("5")).migrate();

        UUID usuario = insertarUsuario();
        UUID abierta1 = insertarSesion(usuario, "hash-abierta-1", null, 12);
        UUID abierta2 = insertarSesion(usuario, "hash-abierta-2", null, 24 * 30);
        UUID vencidaSinRevocar = insertarSesion(usuario, "hash-vencida", null, -5);
        Instant revocadaAntes = Instant.parse("2026-12-01T10:00:00Z");
        UUID yaRevocada = insertarSesion(usuario, "hash-revocada", revocadaAntes, 12);

        flyway(null).migrate();

        Instant despues = Instant.now();
        try (Connection c = conectar()) {
            assertAll(
                    () -> assertEquals(0, contar(c, "SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NULL"),
                            "queda una sesión abierta"),
                    () -> assertTrue(revocadaEn(c, abierta1).isAfter(despues.minusSeconds(120))),
                    () -> assertTrue(revocadaEn(c, abierta2).isAfter(despues.minusSeconds(120))),
                    () -> assertNotNull(revocadaEn(c, vencidaSinRevocar)),
                    () -> assertEquals(revocadaAntes, revocadaEn(c, yaRevocada),
                            "la que ya estaba revocada conserva su fecha"),
                    () -> assertEquals(4, contar(c, "SELECT count(*) FROM identidad.sesion"),
                            "la migración no borra filas: la historia queda"));

            try (PreparedStatement p = c.prepareStatement("""
                    SELECT usuario_id, entidad, resultado, origen, datos_antes::text AS antes,
                           datos_despues::text AS despues
                    FROM identidad.auditoria WHERE accion = 'JWT_CLAVE_DE_FIRMA_CAMBIADA'
                    """); ResultSet fila = p.executeQuery()) {
                assertTrue(fila.next(), "falta la fila de auditoría del cambio de clave");
                String despuesJson = fila.getString("despues");
                assertAll(
                        () -> assertEquals(null, fila.getObject("usuario_id")),
                        () -> assertEquals("clave_de_firma", fila.getString("entidad")),
                        () -> assertEquals("ok", fila.getString("resultado")),
                        () -> assertEquals("sistema", fila.getString("origen")),
                        () -> assertTrue(fila.getString("antes").contains("HS256")),
                        () -> assertTrue(despuesJson.contains("RS256")),
                        () -> assertTrue(despuesJson.replace(" ", "").contains("\"sesiones_cerradas\":3"),
                                despuesJson),
                        () -> assertTrue(!despuesJson.contains("hash-") && !fila.getString("antes").contains("hash-")));
            }
            try (PreparedStatement p = c.prepareStatement("""
                    SELECT description, success FROM identidad.flyway_schema_history WHERE version = '6'
                    """); ResultSet r = p.executeQuery()) {
                assertTrue(r.next(), "no hay V6 en el historial");
                assertEquals("cierre de sesiones por rs256", r.getString("description"));
                assertTrue(r.getBoolean("success"));
            }
        }
    }

    private static UUID insertarUsuario() throws SQLException {
        UUID id = UUID.randomUUID();
        try (Connection c = conectar(); PreparedStatement p = c.prepareStatement("""
                INSERT INTO identidad.usuario (id, correo, telefono, nombre, apellidos, estado, creado_en, actualizado_en)
                VALUES (?, ?, '+527891230000', 'Vieja', 'Sesion', 'PENDIENTE', ?, ?)
                """)) {
            OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
            p.setObject(1, id);
            p.setString(2, "v6-" + id + "@correo.com");
            p.setObject(3, ahora);
            p.setObject(4, ahora);
            p.executeUpdate();
        }
        return id;
    }

    private static UUID insertarSesion(UUID usuario, String hash, Instant revocada, int horasDeVida)
            throws SQLException {
        UUID id = UUID.randomUUID();
        try (Connection c = conectar(); PreparedStatement p = c.prepareStatement("""
                INSERT INTO identidad.sesion (id, usuario_id, token_hash, dispositivo, creado_en, expira_en,
                                              revocada_en, familia)
                VALUES (?, ?, ?, 'Chrome', ?, ?, ?, ?)
                """)) {
            OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
            p.setObject(1, id);
            p.setObject(2, usuario);
            p.setString(3, hash);
            p.setObject(4, ahora.minusHours(1));
            p.setObject(5, ahora.plusHours(horasDeVida));
            p.setObject(6, revocada == null ? null : OffsetDateTime.ofInstant(revocada, ZoneOffset.UTC));
            p.setObject(7, id);
            p.executeUpdate();
        }
        return id;
    }

    private static Instant revocadaEn(Connection c, UUID id) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT revocada_en FROM identidad.sesion WHERE id = ?")) {
            p.setObject(1, id);
            try (ResultSet r = p.executeQuery()) {
                r.next();
                Timestamp marca = r.getTimestamp(1);
                return marca == null ? null : marca.toInstant();
            }
        }
    }

    private static int contar(Connection c, String sql) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql); ResultSet r = p.executeQuery()) {
            r.next();
            return r.getInt(1);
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
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
