package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.application.caso.CerrarSesion;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio.RepositorioSesionesJpa;
import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.SesionFila;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;

/**
 * Pruebas del adaptador de sesiones contra un PostgreSQL 16 real (docs/56 seccion 6, entrega 5c).
 *
 * <p>Cubren lo que el mapeador puede perder en silencio (los 8 campos, las fechas, la IP como
 * {@code inet}), lo que solo la base garantiza (token unico, FK {@code ON DELETE CASCADE}) y lo que
 * el hash del token nunca debe dejar salir: el token en claro.</p>
 *
 * <p>Si Docker no responde, {@code @Testcontainers(disabledWithoutDocker = true)} salta la clase:
 * una prueba que no corrio nunca se reporta como aprobada.</p>
 */
@SpringBootTest(classes = SesionRepositorioTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class SesionRepositorioTest {

    /** Nanosegundos a proposito: la decision 153 los trunca a microsegundos. */
    private static final Instant AHORA = Instant.parse("2026-05-01T10:00:00.123456789Z");
    private static final Instant AHORA_MICROS = Instant.parse("2026-05-01T10:00:00.123456Z");
    private static final Instant CIERRE = Instant.parse("2026-05-01T11:00:00.987654321Z");
    private static final Instant CIERRE_MICROS = Instant.parse("2026-05-01T11:00:00.987654Z");
    private static final String IP = "203.0.113.25";
    private static final java.time.Duration DOCE_HORAS = java.time.Duration.ofHours(12);
    private static final java.time.Duration TREINTA_DIAS = java.time.Duration.ofDays(30);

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
    @EntityScan(basePackageClasses = SesionFila.class)
    @Import(RepositorioSesionesJpa.class)
    static class ConfiguracionDePrueba {
    }

    @Autowired
    private RepositorioSesionesJpa repositorio;

    @BeforeEach
    void limpiar() throws SQLException {
        try (Connection conexion = conectar();
             var sentencia = conexion.createStatement()) {
            sentencia.execute("TRUNCATE identidad.usuario CASCADE");
        }
    }

    @Test
    @DisplayName("guarda y lee de vuelta una sesión abierta, con todos sus campos")
    void guardaYLeeUnaSesionAbierta() throws SQLException {
        UsuarioId usuarioId = crearUsuario();
        Sesion sesion = Sesion.abrir(SesionId.generar(), usuarioId, "hash-del-token",
                "Chrome en Android", IP, TREINTA_DIAS, AHORA);

        repositorio.guardar(sesion);
        Sesion leida = repositorio.buscarPorId(sesion.id()).orElseThrow();

        assertAll(
                () -> assertEquals(sesion.id(), leida.id()),
                () -> assertEquals(usuarioId, leida.usuarioId()),
                () -> assertEquals("hash-del-token", leida.tokenHash()),
                () -> assertEquals("Chrome en Android", leida.dispositivo()),
                () -> assertEquals(IP, leida.ip()),
                () -> assertEquals(AHORA_MICROS, leida.creadoEn()),
                // 30 dias por "recordarme", conservando los microsegundos.
                () -> assertEquals(AHORA_MICROS.plusSeconds(30L * 24 * 60 * 60), leida.expiraEn()),
                () -> assertTrue(leida.revocadaEn().isEmpty()),
                () -> assertEquals(IP, unicoTexto(
                        "SELECT host(ip) FROM identidad.sesion WHERE id = ?", sesion.id().valor())));
    }

    @Test
    @DisplayName("guarda y lee una sesión ya revocada, con su fecha de cierre")
    void guardaYLeeUnaSesionRevocada() {
        UsuarioId usuarioId = crearUsuario();
        Sesion sesion = Sesion.abrir(SesionId.generar(), usuarioId, "hash-del-token",
                "Safari en iPhone", IP, DOCE_HORAS, AHORA);
        sesion.revocar(CIERRE);

        repositorio.guardar(sesion);
        Sesion leida = repositorio.buscarPorId(sesion.id()).orElseThrow();

        assertAll(
                () -> assertEquals(CIERRE_MICROS, leida.revocadaEn().orElseThrow()),
                () -> assertEquals(AHORA_MICROS.plusSeconds(12L * 60 * 60), leida.expiraEn()));
    }

    @Test
    @DisplayName("buscarPorTokenHash encuentra la sesión y el token en claro no está en la fila")
    void buscaPorElHashYNoGuardaElTokenEnClaro() throws SQLException {
        UsuarioId usuarioId = crearUsuario();
        String tokenEnClaro = "token-secreto-que-nadie-debe-ver-0123456789";
        String hash = huella(tokenEnClaro);
        Sesion sesion = Sesion.abrir(SesionId.generar(), usuarioId, hash, null, IP, DOCE_HORAS, AHORA);
        repositorio.guardar(sesion);

        Sesion porHash = repositorio.buscarPorTokenHash(hash).orElseThrow();
        String guardado = unicoTexto(
                "SELECT token_hash FROM identidad.sesion WHERE id = ?", sesion.id().valor());

        assertAll(
                () -> assertEquals(sesion.id(), porHash.id()),
                () -> assertEquals(hash, guardado),
                () -> assertFalse(guardado.contains(tokenEnClaro)),
                () -> assertTrue(repositorio.buscarPorTokenHash(tokenEnClaro).isEmpty()));
    }

    @Test
    @DisplayName("una sesión sin IP se guarda con ip NULL y se lee como cadena vacía")
    void unaSesionSinIpSeGuardaComoNula() throws SQLException {
        UsuarioId usuarioId = crearUsuario();
        Sesion sesion = Sesion.abrir(SesionId.generar(), usuarioId, "hash-sin-ip",
                null, null, DOCE_HORAS, AHORA);

        repositorio.guardar(sesion);

        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(
                     "SELECT ip FROM identidad.sesion WHERE id = ?")) {
            sentencia.setObject(1, sesion.id().valor());
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next());
                assertNull(filas.getObject(1), "ip debe ser NULL en la columna inet");
            }
        }
        assertEquals("", repositorio.buscarPorId(sesion.id()).orElseThrow().ip());
    }

    @Test
    @DisplayName("dos sesiones con el mismo token_hash: la segunda es rechazada por uq_sesion_token_hash")
    void dosSesionesConElMismoTokenHashSonRechazadas() {
        UsuarioId usuarioId = crearUsuario();
        Sesion primera = Sesion.abrir(SesionId.generar(), usuarioId, "mismo-hash",
                "Chrome", IP, DOCE_HORAS, AHORA);
        Sesion segunda = Sesion.abrir(SesionId.generar(), usuarioId, "mismo-hash",
                "Firefox", IP, DOCE_HORAS, AHORA);

        repositorio.guardar(primera);
        DataIntegrityViolationException error = assertThrows(DataIntegrityViolationException.class,
                () -> repositorio.guardar(segunda));

        PSQLException raiz = (PSQLException) buscarCausa(error, PSQLException.class);
        assertAll(
                () -> assertEquals(1, contarSesiones()),
                () -> assertEquals("23505", raiz.getSQLState()),
                () -> assertEquals("uq_sesion_token_hash",
                        raiz.getServerErrorMessage().getConstraint()));
    }

    @Test
    @DisplayName("revocarTodasDe revoca solo las vigentes de esa persona y respeta las de otra")
    void revocarTodasSoloTocaLasVigentesDeEseUsuario() {
        UsuarioId usuarioA = crearUsuario();
        UsuarioId usuarioB = crearUsuario();

        Sesion vivaA = Sesion.abrir(SesionId.generar(), usuarioA, "hash-a-viva",
                "Chrome", IP, DOCE_HORAS, AHORA);
        Sesion yaCerradaA = Sesion.abrir(SesionId.generar(), usuarioA, "hash-a-cerrada",
                "Firefox", IP, DOCE_HORAS, AHORA);
        yaCerradaA.revocar(AHORA.plusSeconds(5));
        Sesion vivaB = Sesion.abrir(SesionId.generar(), usuarioB, "hash-b-viva",
                "Safari", IP, DOCE_HORAS, AHORA);
        repositorio.guardar(vivaA);
        repositorio.guardar(yaCerradaA);
        repositorio.guardar(vivaB);

        Instant revocacion = AHORA.plusSeconds(3600);
        repositorio.revocarTodasDe(usuarioA, revocacion);

        assertAll(
                () -> assertEquals(revocacion.truncatedTo(java.time.temporal.ChronoUnit.MICROS),
                        repositorio.buscarPorId(vivaA.id()).orElseThrow()
                                .revocadaEn().orElseThrow()),
                // La que ya estaba cerrada conserva su fecha original, no la nueva.
                () -> assertEquals(AHORA.plusSeconds(5).truncatedTo(
                                java.time.temporal.ChronoUnit.MICROS),
                        repositorio.buscarPorId(yaCerradaA.id()).orElseThrow()
                                .revocadaEn().orElseThrow()),
                () -> assertTrue(repositorio.buscarPorId(vivaB.id()).orElseThrow()
                        .revocadaEn().isEmpty()));
    }

    @Test
    @DisplayName("al borrar el usuario, la FK ON DELETE CASCADE se lleva sus sesiones")
    void laFkCascadeBorraLasSesiones() throws SQLException {
        UsuarioId usuarioId = crearUsuario();
        repositorio.guardar(Sesion.abrir(SesionId.generar(), usuarioId, "hash-cascade",
                "Chrome", IP, DOCE_HORAS, AHORA));
        assertEquals(1, contarSesiones());

        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(
                     "DELETE FROM identidad.usuario WHERE id = ?")) {
            sentencia.setObject(1, usuarioId.valor());
            sentencia.executeUpdate();
        }

        assertEquals(0, contarSesiones());
    }

    @Test
    @DisplayName("una copia previa a revocarTodasDe tampoco resucita la sesión: falla (156 + 158)")
    void guardarNoResucitaUnaSesionYaRevocada() {
        UsuarioId usuarioId = crearUsuario();
        Sesion sesion = Sesion.abrir(SesionId.generar(), usuarioId, "hash-que-no-resucita",
                "Chrome", IP, DOCE_HORAS, AHORA);
        repositorio.guardar(sesion);
        // Copia leída antes del cierre: para el objeto, la sesión sigue abierta.
        Sesion obsoleta = repositorio.buscarPorId(sesion.id()).orElseThrow();
        assertTrue(obsoleta.revocadaEn().isEmpty());

        Instant revocacion = AHORA.plusSeconds(3600);
        repositorio.revocarTodasDe(usuarioId, revocacion);

        // Decisión 158: el UPDATE masivo sube la versión; la copia vieja ya no puede escribir.
        // Si un camino futuro se saltara el bloqueo, la 156 conserva igual el cierre.
        assertThrows(ConcurrenciaEnConflicto.class, () -> repositorio.guardar(obsoleta));

        Sesion leida = repositorio.buscarPorTokenHash(obsoleta.tokenHash()).orElseThrow();
        assertAll(
                () -> assertEquals(revocacion.truncatedTo(java.time.temporal.ChronoUnit.MICROS),
                        leida.revocadaEn().orElseThrow(), "guardar escribió NULL sobre una revocación"),
                () -> assertFalse(leida.estaVigente(revocacion.plusSeconds(1))),
                () -> assertFalse(leida.estaVigente(AHORA)));
    }

    @Test
    @DisplayName("CerrarSesion (revocar y guardar) persiste la revocación sobre una fila abierta")
    void cerrarSesionPersisteLaRevocacion() {
        UsuarioId usuarioId = crearUsuario();
        Sesion sesion = Sesion.abrir(SesionId.generar(), usuarioId, "hash-cierre-normal",
                "Chrome", IP, DOCE_HORAS, AHORA);
        repositorio.guardar(sesion);

        // El camino normal: el objeto se revoca y se guarda; el cierre sí debe persistirse.
        sesion.revocar(CIERRE);
        repositorio.guardar(sesion);

        Sesion leida = repositorio.buscarPorTokenHash(sesion.tokenHash()).orElseThrow();
        assertAll(
                () -> assertEquals(CIERRE_MICROS, leida.revocadaEn().orElseThrow()),
                () -> assertFalse(leida.estaVigente(CIERRE.plusSeconds(1))));
    }

    @Test
    @DisplayName("una sesión leída antes del cierre no puede resucitarse: falla (decisión 158)")
    void unaSesionObsoletaNoResucita() {
        UsuarioId usuarioId = crearUsuario();
        Sesion sesion = Sesion.abrir(SesionId.generar(), usuarioId, "hash-no-resucita-158",
                "Chrome", IP, DOCE_HORAS, AHORA);
        repositorio.guardar(sesion); // versión 0

        Sesion copiaVieja = repositorio.buscarPorId(sesion.id()).orElseThrow();
        Sesion copiaNueva = repositorio.buscarPorId(sesion.id()).orElseThrow();

        // Cierre legítimo sobre la copia fresca.
        copiaNueva.revocar(CIERRE);
        repositorio.guardar(copiaNueva); // versión 1

        // La copia vieja todavía se cree abierta, pero ya no puede escribir.
        assertThrows(ConcurrenciaEnConflicto.class, () -> repositorio.guardar(copiaVieja));

        Sesion leida = repositorio.buscarPorId(sesion.id()).orElseThrow();
        assertAll(
                () -> assertEquals(CIERRE_MICROS, leida.revocadaEn().orElseThrow()),
                () -> assertFalse(leida.estaVigente(CIERRE.plusSeconds(1)),
                        "guardar resucitó una sesión cerrada"));
    }

    @Test
    @DisplayName("guarda y lee familia y reemplazada_por de una rotación (V3)")
    void guardaYLeeLaRotacion() throws SQLException {
        UsuarioId usuarioId = crearUsuario();
        Sesion primera = Sesion.abrir(SesionId.generar(), usuarioId, "hash-refresco-1",
                "Chrome", IP, DOCE_HORAS, AHORA);
        repositorio.guardar(primera);

        SesionId nuevaId = SesionId.generar();
        Sesion nueva = Sesion.heredar(nuevaId, primera, "hash-refresco-2", AHORA.plusSeconds(60));
        primera.reemplazarPor(nuevaId, AHORA.plusSeconds(60));
        repositorio.guardar(primera);
        repositorio.guardar(nueva);

        Sesion viejaLeida = repositorio.buscarPorId(primera.id()).orElseThrow();
        Sesion nuevaLeida = repositorio.buscarPorId(nuevaId).orElseThrow();

        assertAll(
                () -> assertEquals(primera.familia(), nuevaLeida.familia(),
                        "la rotación hereda la familia"),
                () -> assertEquals(nuevaId, viejaLeida.reemplazadaPor().orElseThrow(),
                        "la fila usada apunta a su sustituta"),
                () -> assertTrue(viejaLeida.fueReemplazada()),
                () -> assertEquals(AHORA_MICROS.plusSeconds(60),
                        viejaLeida.revocadaEn().orElseThrow()),
                () -> assertTrue(nuevaLeida.reemplazadaPor().isEmpty()),
                () -> assertNull(unicoTexto(
                        "SELECT reemplazada_por::text FROM identidad.sesion WHERE id = ?",
                        nuevaId.valor()), "la fila nueva no ha sido usada"),
                () -> assertEquals(primera.familia().valor(), unicoUuid(
                        "SELECT familia FROM identidad.sesion WHERE id = ?", nuevaId.valor())));
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    private static UsuarioId crearUsuario() {
        UsuarioId id = UsuarioId.generar();
        String sql = """
                INSERT INTO identidad.usuario (
                    id, correo, telefono, nombre, apellidos, estado, creado_en, actualizado_en
                ) VALUES (?, ?, ?, 'Persona', 'De Prueba', 'PENDIENTE', ?, ?)
                """;
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, id.valor());
            sentencia.setString(2, "persona-" + id.valor() + "@correo.com");
            // El telefono no se repite mientras dure la prueba; se deriva del id.
            sentencia.setString(3, "+52" + id.valor().toString().substring(0, 10)
                    .replaceAll("[^0-9]", "0"));
            sentencia.setObject(4, OffsetDateTime.ofInstant(AHORA, ZoneOffset.UTC));
            sentencia.setObject(5, OffsetDateTime.ofInstant(AHORA, ZoneOffset.UTC));
            sentencia.executeUpdate();
            return id;
        } catch (SQLException error) {
            throw new IllegalStateException("No se pudo crear el usuario de prueba", error);
        }
    }

    private static int contarSesiones() throws SQLException {
        try (Connection conexion = conectar();
             var sentencia = conexion.createStatement();
             ResultSet filas = sentencia.executeQuery("SELECT count(*) FROM identidad.sesion")) {
            filas.next();
            return filas.getInt(1);
        }
    }

    private static Connection conectar() throws SQLException {
        return DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static String unicoTexto(String sql, Object parametro) throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, parametro);
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next(), "La consulta no devolvió filas: " + sql);
                return filas.getString(1);
            }
        }
    }

    private static UUID unicoUuid(String sql, Object parametro) throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, parametro);
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next(), "La consulta no devolvió filas: " + sql);
                return (UUID) filas.getObject(1);
            }
        }
    }

    private static Throwable buscarCausa(Throwable error, Class<? extends Throwable> tipo) {
        Throwable causa = error;
        while (causa != null && !tipo.isInstance(causa)) {
            causa = causa.getCause();
        }
        if (causa == null) {
            throw new AssertionError("No se encontró " + tipo.getSimpleName() + " en la cadena",
                    error);
        }
        return causa;
    }

    /** SHA-256 en hexadecimal, igual que la aplicación hashea el token (docs/55 sección 5). */
    private static String huella(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Esta máquina no tiene SHA-256", imposible);
        }
    }
}
