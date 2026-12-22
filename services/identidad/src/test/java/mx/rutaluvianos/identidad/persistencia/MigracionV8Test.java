package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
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
 * V8 (cambio I, docs/83 I8, I10, I11): la base misma rechaza lo que la invitación no permite aunque alguien
 * se salte la aplicación: un rol fuera del techo (admin, dueño, global), un rol de negocio sin negocio o uno
 * de plataforma con negocio, dos pendientes iguales (también en plataforma, donde el negocio es NULL), un
 * enlace repetido y una aceptada sin persona.
 */
@Testcontainers(disabledWithoutDocker = true)
class MigracionV8Test {

    private static final UUID NEGOCIO = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OTRO_NEGOCIO = UUID.fromString("22222222-2222-2222-2222-222222222222");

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
    @DisplayName("El techo del catálogo lo repite la base: ni admin, ni dueño, ni roles globales, ni uno inventado")
    void elRolEstaEnElTecho() throws SQLException {
        assertAll(
                () -> assertRechaza("chk_invitacion_", "admin", null, "PENDIENTE"),
                () -> assertRechaza("chk_invitacion_", "dueno", NEGOCIO, "PENDIENTE"),
                () -> assertRechaza("chk_invitacion_", "cliente", null, "PENDIENTE"),
                () -> assertRechaza("chk_invitacion_", "repartidor", null, "PENDIENTE"),
                () -> assertRechaza("chk_invitacion_", "inventado", null, "PENDIENTE"));
    }

    @Test
    @DisplayName("Regla 5: un rol de negocio exige negocio y uno de plataforma no lo admite")
    void elAmbitoCuadra() throws SQLException {
        assertAll(
                () -> assertRechaza("chk_invitacion_ambito", "empleado", null, "PENDIENTE"),
                () -> assertRechaza("chk_invitacion_ambito", "encargado", null, "PENDIENTE"),
                () -> assertRechaza("chk_invitacion_ambito", "soporte", NEGOCIO, "PENDIENTE"),
                () -> assertRechaza("chk_invitacion_ambito", "operador", NEGOCIO, "PENDIENTE"));
    }

    @Test
    @DisplayName("El estado es uno de cuatro; el vencimiento es posterior a la creación")
    void estadoYVigencia() throws SQLException {
        assertAll(
                () -> assertRechaza("chk_invitacion_estado", "empleado", NEGOCIO, "BORRADA"),
                () -> assertRechazaVigencia());
    }

    @Test
    @DisplayName("Aceptada <=> trae fecha y persona: una aceptada sin persona, o una pendiente con persona, no existen")
    void aceptadaConPersona() throws SQLException {
        assertAll(
                () -> assertRechaza("chk_invitacion_aceptada", "empleado", NEGOCIO, "ACEPTADA"),
                () -> assertRechazaPendienteConPersona());
    }

    @Test
    @DisplayName("I8: una sola PENDIENTE por correo, rol y negocio; también en plataforma (negocio NULL); otro negocio sí")
    void unaSolaPendiente() throws SQLException {
        String correo = "unica-%s@correo.com".formatted(UUID.randomUUID());
        String correoPlataforma = "plat-%s@correo.com".formatted(UUID.randomUUID());
        try (Connection c = conectar()) {
            insertar(c, correo, "empleado", NEGOCIO, "PENDIENTE", hash());
            insertar(c, correoPlataforma, "soporte", null, "PENDIENTE", hash());

            SQLException deNegocio = assertThrows(SQLException.class,
                    () -> insertar(c, correo, "empleado", NEGOCIO, "PENDIENTE", hash()));
            SQLException dePlataforma = assertThrows(SQLException.class,
                    () -> insertar(c, correoPlataforma, "soporte", null, "PENDIENTE", hash()));

            assertAll(
                    () -> assertEquals("23505", deNegocio.getSQLState()),
                    () -> assertEquals("23505", dePlataforma.getSQLState(),
                            "dos NULL no chocan en un índice normal: el de ceros cierra ese hueco"),
                    () -> assertEquals(1, contar(c, correo, "PENDIENTE")));

            // Otro negocio, otro rol y una ya anulada no estorban.
            insertar(c, correo, "empleado", OTRO_NEGOCIO, "PENDIENTE", hash());
            insertar(c, correo, "encargado", NEGOCIO, "PENDIENTE", hash());
            insertar(c, correo, "empleado", NEGOCIO, "ANULADA", hash());
            assertEquals(3, contar(c, correo, "PENDIENTE"));
        }
    }

    @Test
    @DisplayName("Anular libera el hueco: después de anular se puede crear otra PENDIENTE igual")
    void anularLiberaElHueco() throws SQLException {
        String correo = "libera-%s@correo.com".formatted(UUID.randomUUID());
        try (Connection c = conectar()) {
            insertar(c, correo, "empleado", NEGOCIO, "PENDIENTE", hash());
            try (Statement s = c.createStatement()) {
                s.executeUpdate("UPDATE identidad.invitacion SET estado = 'ANULADA' WHERE correo = '%s'"
                        .formatted(correo));
            }
            insertar(c, correo, "empleado", NEGOCIO, "PENDIENTE", hash());
            assertEquals(1, contar(c, correo, "PENDIENTE"));
        }
    }

    @Test
    @DisplayName("I10: la huella del enlace es única: el mismo enlace no puede ser de dos invitaciones")
    void laHuellaEsUnica() throws SQLException {
        String hash = hash();
        try (Connection c = conectar()) {
            insertar(c, "uno-%s@correo.com".formatted(UUID.randomUUID()), "empleado", NEGOCIO, "PENDIENTE", hash);
            SQLException error = assertThrows(SQLException.class, () -> insertar(c,
                    "dos-%s@correo.com".formatted(UUID.randomUUID()), "empleado", NEGOCIO, "PENDIENTE", hash));
            assertEquals("23505", error.getSQLState());
        }
    }

    @Test
    @DisplayName("La persona que aceptó tiene que existir: la llave diferida lo comprueba al confirmar")
    void laPersonaExiste() throws SQLException {
        try (Connection c = conectar()) {
            c.setAutoCommit(false);
            try (PreparedStatement s = c.prepareStatement("""
                    INSERT INTO identidad.invitacion (id, correo, rol, negocio_id, invitado_por, token_hash,
                        creado_en, vence_en, estado, aceptada_en, usuario_id, actualizado_en)
                    VALUES (?, ?, 'empleado', ?, ?, ?, now(), now() + interval '1 hour', 'ACEPTADA', now(), ?, now())
                    """)) {
                s.setObject(1, UUID.randomUUID());
                s.setString(2, "fantasma-%s@correo.com".formatted(UUID.randomUUID()));
                s.setObject(3, NEGOCIO);
                s.setObject(4, UUID.randomUUID());
                s.setString(5, hash());
                s.setObject(6, UUID.randomUUID());
                s.executeUpdate();
            }
            SQLException error = assertThrows(SQLException.class, c::commit);
            assertEquals("23503", error.getSQLState(), "llave foránea a usuario");
            c.rollback();
        }
    }

    // ------------------------------------------------------------------

    private static void assertRechaza(String restriccion, String rol, UUID negocio, String estado)
            throws SQLException {
        try (Connection c = conectar()) {
            SQLException error = assertThrows(SQLException.class, () -> insertar(c,
                    "x-%s@correo.com".formatted(UUID.randomUUID()), rol, negocio, estado, hash()),
                    "se esperaba rechazo de %s con rol %s".formatted(restriccion, rol));
            assertEquals("23514", error.getSQLState(), error.getMessage());
            assertEquals(true, error.getMessage().contains(restriccion), error.getMessage());
        }
    }

    private static void assertRechazaVigencia() throws SQLException {
        try (Connection c = conectar();
                PreparedStatement s = c.prepareStatement("""
                        INSERT INTO identidad.invitacion (id, correo, rol, negocio_id, invitado_por, token_hash,
                            creado_en, vence_en, estado, actualizado_en)
                        VALUES (?, ?, 'empleado', ?, ?, ?, now(), now(), 'PENDIENTE', now())
                        """)) {
            s.setObject(1, UUID.randomUUID());
            s.setString(2, "v-%s@correo.com".formatted(UUID.randomUUID()));
            s.setObject(3, NEGOCIO);
            s.setObject(4, UUID.randomUUID());
            s.setString(5, hash());
            SQLException error = assertThrows(SQLException.class, s::executeUpdate);
            assertEquals(true, error.getMessage().contains("chk_invitacion_vigencia"), error.getMessage());
        }
    }

    private static void assertRechazaPendienteConPersona() throws SQLException {
        try (Connection c = conectar();
                PreparedStatement s = c.prepareStatement("""
                        INSERT INTO identidad.invitacion (id, correo, rol, negocio_id, invitado_por, token_hash,
                            creado_en, vence_en, estado, usuario_id, actualizado_en)
                        VALUES (?, ?, 'empleado', ?, ?, ?, now(), now() + interval '1 hour', 'PENDIENTE', ?, now())
                        """)) {
            s.setObject(1, UUID.randomUUID());
            s.setString(2, "p-%s@correo.com".formatted(UUID.randomUUID()));
            s.setObject(3, NEGOCIO);
            s.setObject(4, UUID.randomUUID());
            s.setString(5, hash());
            s.setObject(6, UUID.randomUUID());
            SQLException error = assertThrows(SQLException.class, s::executeUpdate);
            assertEquals(true, error.getMessage().contains("chk_invitacion_aceptada"), error.getMessage());
        }
    }

    private static void insertar(Connection c, String correo, String rol, UUID negocio, String estado,
            String hash) throws SQLException {
        boolean aceptada = "ACEPTADA".equals(estado);
        try (PreparedStatement s = c.prepareStatement("""
                INSERT INTO identidad.invitacion (id, correo, rol, negocio_id, invitado_por, token_hash,
                    creado_en, vence_en, estado, aceptada_en, actualizado_en)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)) {
            OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
            s.setObject(1, UUID.randomUUID());
            s.setString(2, correo);
            s.setString(3, rol);
            s.setObject(4, negocio);
            s.setObject(5, UUID.randomUUID());
            s.setString(6, hash);
            s.setObject(7, ahora);
            s.setObject(8, ahora.plusHours(48));
            s.setString(9, estado);
            s.setObject(10, aceptada ? ahora : null);
            s.setObject(11, ahora);
            s.executeUpdate();
        }
    }

    private static int contar(Connection c, String correo, String estado) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(
                "SELECT count(*) FROM identidad.invitacion WHERE correo = ? AND estado = ?")) {
            s.setString(1, correo);
            s.setString(2, estado);
            var r = s.executeQuery();
            r.next();
            return r.getInt(1);
        }
    }

    private static String hash() {
        return UUID.randomUUID().toString().replace("-", "").repeat(2);
    }

    private static Connection conectar() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
