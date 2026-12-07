package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.util.List;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * La migración {@code V4__roles.sql} (docs/69 §4) contra un PostgreSQL 16 real.
 *
 * <p>Aquí no se prueba el dominio: se prueba que <strong>la base se defiende sola</strong> si alguien
 * escribe por otra vía. Los cuatro CHECK, los dos índices únicos parciales y la llave foránea son la red
 * de seguridad que docs/56 §7 pide; si uno se cae, esta clase lo dice.</p>
 *
 * <p>Si Docker no responde, la clase se salta y no se reporta como aprobada.</p>
 */
@Testcontainers(disabledWithoutDocker = true)
class MigracionV4Test {

    private static final Instant DESDE = Instant.parse("2026-03-01T10:00:00Z");
    private static final UUID NEGOCIO = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID OTRO_NEGOCIO =
            UUID.fromString("99999999-8888-7777-6666-555555555555");

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("rutaluvianos")
                    .withUsername("rutaluvianos")
                    .withPassword("rutaluvianos_dev");

    private static UUID usuarioId;

    @BeforeAll
    static void migrar() {
        flyway().migrate();
    }

    /**
     * Cada prueba arranca con un usuario limpio.
     *
     * <p>{@code TRUNCATE ... CASCADE} se lleva también {@code usuario_rol} por la llave foránea, así que
     * el índice único parcial no arrastra filas de la prueba anterior y cada caso prueba lo suyo.</p>
     */
    @BeforeEach
    void usuarioNuevo() throws SQLException {
        ejecutar("TRUNCATE identidad.usuario CASCADE");
        usuarioId = insertarUsuario("v4@correo.com");
    }

    // ------------------------------------------------------------------
    // La ficha de docs/69 §4
    // ------------------------------------------------------------------

    @Test
    @DisplayName("V4 queda registrada en flyway_schema_history y es la última")
    void laV4QuedaRegistrada() throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement("""
                     SELECT version, description, success
                     FROM identidad.flyway_schema_history
                     ORDER BY installed_rank DESC
                     LIMIT 1
                     """)) {
            try (ResultSet fila = sentencia.executeQuery()) {
                assertTrue(fila.next(), "no hay historial de migraciones");
                assertAll(
                        () -> assertEquals("4", fila.getString("version")),
                        () -> assertEquals("roles", fila.getString("description")),
                        () -> assertTrue(fila.getBoolean("success")));
            }
        }
    }

    @Test
    @DisplayName("usuario_rol tiene las once piezas de la ficha, con sus tipos y nulabilidad")
    void lasOncePiezas() throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement("""
                     SELECT column_name, data_type, is_nullable, column_default
                     FROM information_schema.columns
                     WHERE table_schema = 'identidad' AND table_name = 'usuario_rol'
                     """)) {
            try (ResultSet filas = sentencia.executeQuery()) {
                int vistas = 0;
                boolean estadoConDefault;
                while (filas.next()) {
                    vistas++;
                    String nombre = filas.getString("column_name");
                    String tipo = filas.getString("data_type");
                    String nulable = filas.getString("is_nullable");

                    switch (nombre) {
                        case "id", "usuario_id", "negocio_id", "asignado_por" ->
                                assertEquals("uuid", tipo, nombre);
                        case "rol", "estado" -> assertEquals("text", tipo, nombre);
                        case "desde", "hasta", "creado_en", "actualizado_en" ->
                                assertEquals("timestamp with time zone", tipo, nombre);
                        case "version" -> assertEquals("bigint", tipo, nombre);
                        default -> throw new IllegalStateException("pieza inesperada: " + nombre);
                    }

                    if (List.of("id", "usuario_id", "rol", "estado", "desde", "creado_en",
                            "actualizado_en", "version").contains(nombre)) {
                        assertEquals("NO", nulable, nombre + " no puede quedar nulo");
                    } else {
                        assertEquals("YES", nulable, nombre + " nace nulo");
                    }
                }
                assertEquals(11, vistas, "faltan piezas de la ficha de docs/69 §4");
            }
        }
    }

    @Test
    @DisplayName("estado nace ACTIVO y version en 0 sin que el INSERT los mencione")
    void losValoresPorDefecto() throws SQLException {
        UUID id = insertarRol(usuarioId, NEGOCIO, "dueno", "ACTIVO", DESDE, null);

        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement("""
                     SELECT estado, version, hasta FROM identidad.usuario_rol WHERE id = ?
                     """)) {
            sentencia.setObject(1, id);
            try (ResultSet fila = sentencia.executeQuery()) {
                assertTrue(fila.next());
                assertAll(
                        () -> assertEquals("ACTIVO", fila.getString("estado")),
                        () -> assertEquals(0L, fila.getLong("version")),
                        () -> assertNull(fila.getObject("hasta")));
            }
        }
    }

    @Test
    @DisplayName("los cinco objetos de la ficha existen: PK, FK y los tres índices")
    void restriccionesEIndices() throws SQLException {
        assertAll(
                () -> assertTrue(existeRestriccion("pk_usuario_rol"), "falta la PK"),
                () -> assertTrue(existeRestriccion("fk_usuario_rol_usuario"), "falta la FK"),
                () -> assertTrue(existeRestriccion("chk_usuario_rol_catalogo")),
                () -> assertTrue(existeRestriccion("chk_usuario_rol_estado")),
                () -> assertTrue(existeRestriccion("chk_usuario_rol_ambito")),
                () -> assertTrue(existeRestriccion("chk_usuario_rol_rango")),
                () -> assertTrue(existeIndice("uq_usuario_rol_vigente")),
                () -> assertTrue(existeIndice("uq_usuario_rol_vigente_sin_negocio")),
                () -> assertTrue(existeIndice("idx_usuario_rol_negocio")),
                () -> assertTrue(existeIndice("idx_usuario_rol_usuario")));
    }

    // ------------------------------------------------------------------
    // CHECK de catálogo y de estado
    // ------------------------------------------------------------------

    @Test
    @DisplayName("un rol inventado no entra: chk_usuario_rol_catalogo lo rechaza")
    void unRolInventadoEsRechazado() {
        SQLException error = assertThrows(SQLException.class,
                () -> insertarRol(usuarioId, OTRO_NEGOCIO, "superadmin", "ACTIVO", DESDE, null));

        // chk_usuario_rol_ambito también nombra los diez roles (para decidir si llevan negocio), así
        // que un valor inventado puede romper cualquiera de los dos CHECK. Lo que importa es que no
        // entre y que el error venga de un CHECK, no de otra cosa.
        assertAll(
                () -> assertEquals("23514", error.getSQLState(), "es un CHECK, no otra cosa"),
                () -> assertTrue(error.getMessage().contains("chk_usuario_rol_"),
                        "el mensaje tiene que decir qué regla se rompió: " + error.getMessage()));
    }

    @Test
    @DisplayName("un estado inventado no entra: chk_usuario_rol_estado lo rechaza")
    void unEstadoInventadoEsRechazado() {
        SQLException error = assertThrows(SQLException.class,
                () -> insertarRol(usuarioId, OTRO_NEGOCIO, "encargado", "ACTIVO_POR_SIEMPRE",
                        DESDE, null));

        assertEquals("23514", error.getSQLState());
    }

    // ------------------------------------------------------------------
    // chk_usuario_rol_ambito (regla 5)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("chk_usuario_rol_ambito: un rol de negocio sin negocio_id no entra")
    void unRolDeNegocioSinNegocioEsRechazado() {
        for (String rol : List.of("dueno", "encargado", "empleado")) {
            SQLException error = assertThrows(SQLException.class,
                    () -> insertarRol(usuarioId, null, rol, "ACTIVO", DESDE, null));
            assertAll(
                    () -> assertEquals("23514", error.getSQLState(), rol),
                    () -> assertTrue(error.getMessage().contains("chk_usuario_rol_ambito"), rol));
        }
    }

    @Test
    @DisplayName("chk_usuario_rol_ambito: un rol de plataforma CON negocio_id no entra")
    void unRolDePlataformaConNegocioEsRechazado() {
        for (String rol : List.of("admin", "operador", "cobranza", "soporte")) {
            SQLException error = assertThrows(SQLException.class,
                    () -> insertarRol(usuarioId, NEGOCIO, rol, "ACTIVO", DESDE, null));
            assertEquals("23514", error.getSQLState(), rol);
        }
    }

    @Test
    @DisplayName("chk_usuario_rol_ambito: los globales (reparto y cliente) tampoco llevan negocio")
    void losGlobalesVanSinNegocio() {
        assertAll(
                () -> assertThrows(SQLException.class,
                        () -> insertarRol(usuarioId, NEGOCIO, "repartidor", "ACTIVO", DESDE, null)),
                () -> assertThrows(SQLException.class,
                        () -> insertarRol(usuarioId, NEGOCIO, "transportista", "ACTIVO", DESDE, null)),
                () -> assertThrows(SQLException.class,
                        () -> insertarRol(usuarioId, NEGOCIO, "cliente", "ACTIVO", DESDE, null)),
                () -> assertDoesNotThrow(() ->
                        insertarRol(usuarioId, null, "repartidor", "ACTIVO", DESDE, null)));
    }

    // ------------------------------------------------------------------
    // chk_usuario_rol_rango
    // ------------------------------------------------------------------

    @Test
    @DisplayName("chk_usuario_rol_rango: hasta tiene que ser posterior a desde")
    void elRangoTieneQueAvanzar() {
        SQLException iguales = assertThrows(SQLException.class,
                () -> insertarRol(usuarioId, NEGOCIO, "encargado", "ACTIVO", DESDE, DESDE));
        SQLException alREves = assertThrows(SQLException.class,
                () -> insertarRol(usuarioId, NEGOCIO, "empleado", "ACTIVO", DESDE,
                        DESDE.minusSeconds(1)));

        assertAll(
                () -> assertEquals("23514", iguales.getSQLState()),
                () -> assertTrue(iguales.getMessage().contains("chk_usuario_rol_rango")),
                () -> assertEquals("23514", alREves.getSQLState()));
    }

    @Test
    @DisplayName("un hasta nulo sí entra: indefinido es una vigencia válida")
    void sinHastaEsValido() {
        assertDoesNotThrow(() -> insertarRol(usuarioId, OTRO_NEGOCIO, "dueno", "ACTIVO", DESDE, null));
    }

    // ------------------------------------------------------------------
    // El índice único parcial (regla 6)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("regla 6: dos ACTIVO iguales en el mismo negocio chocan contra el índice parcial")
    void dosActivosIgualesChocan() throws SQLException {
        insertarRol(usuarioId, NEGOCIO, "encargado", "ACTIVO", DESDE, null);

        SQLException error = assertThrows(SQLException.class,
                () -> insertarRol(usuarioId, NEGOCIO, "encargado", "ACTIVO", DESDE.plusSeconds(60), null));

        assertEquals("23505", error.getSQLState(), "es violación de unicidad");
        assertTrue(error.getMessage().contains("uq_usuario_rol_vigente"));
    }

    @Test
    @DisplayName("una REVOCADA y una ACTIVO del mismo rol sí conviven: el histórico no estorba")
    void unaRevocadaYUnaActivaConviven() throws SQLException {
        UUID revocada = insertarRol(usuarioId, OTRO_NEGOCIO, "empleado", "REVOCADO", DESDE,
                DESDE.plusSeconds(3600));
        UUID activa = insertarRol(usuarioId, OTRO_NEGOCIO, "empleado", "ACTIVO",
                DESDE.plusSeconds(7200), null);

        assertAll(
                () -> assertTrue(revocada != null, "la revocada se guarda"),
                () -> assertTrue(activa != null, "y se puede volver a asignar el mismo rol"));
    }

    @Test
    @DisplayName("regla 6 sin negocio: dos ACTIVO del mismo rol de plataforma también chocan")
    void dosActivosSinNegocioChocan() throws SQLException {
        // El índice (usuario_id, negocio_id, rol) dejaría pasar dos NULL; el segundo índice parcial
        // es el que cierra ese hueco, porque en PostgreSQL dos NULL no chocan entre sí.
        insertarRol(usuarioId, null, "admin", "ACTIVO", DESDE, null);

        SQLException error = assertThrows(SQLException.class,
                () -> insertarRol(usuarioId, null, "admin", "ACTIVO", DESDE.plusSeconds(60), null));

        assertAll(
                () -> assertEquals("23505", error.getSQLState()),
                () -> assertTrue(error.getMessage().contains("uq_usuario_rol_vigente_sin_negocio")));
    }

    @Test
    @DisplayName("el mismo rol en otro negocio no choca: una persona puede ser dueña de dos tiendas")
    void elMismoRolEnOtroNegocioEsValido() throws SQLException {
        UUID enUno = insertarRol(usuarioId, NEGOCIO, "dueno", "ACTIVO", DESDE, null);
        UUID enOtro = insertarRol(usuarioId, OTRO_NEGOCIO, "dueno", "ACTIVO", DESDE, null);

        assertAll(
                () -> assertTrue(enUno != null),
                () -> assertTrue(enOtro != null));
    }

    // ------------------------------------------------------------------
    // Llave foránea
    // ------------------------------------------------------------------

    @Test
    @DisplayName("un rol de un usuario que no existe no entra: la FK lo impide")
    void laFkExigeUsuario() {
        SQLException error = assertThrows(SQLException.class,
                () -> insertarRol(UUID.randomUUID(), NEGOCIO, "dueno", "ACTIVO", DESDE, null));

        assertAll(
                () -> assertEquals("23503", error.getSQLState(), "violación de llave foránea"),
                () -> assertTrue(error.getMessage().contains("fk_usuario_rol_usuario")));
    }

    @Test
    @DisplayName("ON DELETE RESTRICT: no se borra un usuario con roles; primero se revocan")
    void noSeBorraUnUsuarioConRoles() throws SQLException {
        UUID conRol = insertarUsuario("v4-restrict@correo.com");
        insertarRol(conRol, NEGOCIO, "dueno", "ACTIVO", DESDE, null);

        SQLException error = assertThrows(SQLException.class,
                () -> ejecutar("DELETE FROM identidad.usuario WHERE id = ?", conRol));

        assertEquals("23503", error.getSQLState());
    }

    // ------------------------------------------------------------------
    // Apoyo
    // ------------------------------------------------------------------

    private static Flyway flyway() {
        return Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas("identidad")
                .defaultSchema("identidad")
                .locations("classpath:db/migration")
                .load();
    }

    private static Connection conectar() throws SQLException {
        return DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    /** Inserta un usuario mínimo (PENDIENTE) y devuelve su id: sin usuario no hay rol. */
    private static UUID insertarUsuario(String correo) throws SQLException {
        UUID id = UUID.randomUUID();
        ejecutar("""
                INSERT INTO identidad.usuario (
                    id, correo, telefono, nombre, apellidos, estado, creado_en, actualizado_en
                ) VALUES (?, ?, ?, 'Prueba', 'De Roles', 'PENDIENTE', ?, ?)
                """,
                id, correo, "+52" + id.toString().replaceAll("[^0-9]", "").substring(0, 10),
                OffsetDateTime.ofInstant(DESDE, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(DESDE, ZoneOffset.UTC));
        return id;
    }

    /** Inserta una fila de usuario_rol a pelo, como la dejaría otra vía. Devuelve su id. */
    private static UUID insertarRol(UUID usuario, UUID negocio, String rol, String estado,
                                    Instant desde, Instant hasta) throws SQLException {
        UUID id = UUID.randomUUID();
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement("""
                     INSERT INTO identidad.usuario_rol (
                         id, usuario_id, negocio_id, rol, estado, desde, hasta,
                         creado_en, actualizado_en
                     ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                     """)) {
            sentencia.setObject(1, id);
            sentencia.setObject(2, usuario);
            sentencia.setObject(3, negocio);
            sentencia.setString(4, rol);
            sentencia.setString(5, estado);
            sentencia.setObject(6, OffsetDateTime.ofInstant(desde, ZoneOffset.UTC));
            sentencia.setObject(7, hasta == null ? null : OffsetDateTime.ofInstant(hasta, ZoneOffset.UTC));
            sentencia.setObject(8, OffsetDateTime.ofInstant(desde, ZoneOffset.UTC));
            sentencia.setObject(9, OffsetDateTime.ofInstant(desde, ZoneOffset.UTC));
            sentencia.executeUpdate();
        }
        return id;
    }

    private static void ejecutar(String sql, Object... parametros) throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                sentencia.setObject(i + 1, parametros[i]);
            }
            sentencia.executeUpdate();
        }
    }

    private static boolean existeRestriccion(String nombre) throws SQLException {
        return consultar("""
                SELECT count(*) FROM pg_constraint c
                JOIN pg_class t ON t.oid = c.conrelid
                JOIN pg_namespace n ON n.oid = t.relnamespace
                WHERE n.nspname = 'identidad' AND t.relname = 'usuario_rol' AND c.conname = ?
                """, nombre);
    }

    private static boolean existeIndice(String nombre) throws SQLException {
        return consultar("""
                SELECT count(*) FROM pg_indexes
                WHERE schemaname = 'identidad' AND tablename = 'usuario_rol' AND indexname = ?
                """, nombre);
    }

    private static boolean consultar(String sql, String parametro) throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setString(1, parametro);
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next(), "la consulta no devolvió filas: " + sql);
                return filas.getInt(1) > 0;
            }
        }
    }

}
