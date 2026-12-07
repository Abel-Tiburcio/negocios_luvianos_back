package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.CodigoAccesoFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio.RepositorioCodigosJpa;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.valor.CodigoId;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;

/**
 * Pruebas del adaptador de códigos de acceso contra un PostgreSQL 16 real (docs/56 sección 6,
 * entrega 5c).
 *
 * <p>Lo importante aqui: {@code buscarVigente} devuelve el mas reciente <strong>no usado</strong>
 * del tipo pedido, {@code invalidarAnteriores} <strong>marca</strong> en vez de borrar (si borrara,
 * el limite de envios se podria saltar), {@code contarEnviados} respeta las ventanas de 1 h y 24 h,
 * y en la fila queda el hash, nunca el codigo en claro.</p>
 */
@SpringBootTest(classes = CodigoRepositorioTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class CodigoRepositorioTest {

    private static final Instant AHORA = Instant.parse("2026-05-01T10:00:00.123456Z").truncatedTo(
            ChronoUnit.MICROS);

    /** Nanosegundos a proposito: la decision 153/157 los trunca a microsegundos. */
    private static final Instant NANOS = Instant.parse("2026-05-01T09:00:00.123456789Z");
    private static final Instant NANOS_MICROS = Instant.parse("2026-05-01T09:00:00.123456Z");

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
    @EntityScan(basePackageClasses = CodigoAccesoFila.class)
    @Import(RepositorioCodigosJpa.class)
    static class ConfiguracionDePrueba {
    }

    @Autowired
    private RepositorioCodigosJpa repositorio;

    @BeforeEach
    void limpiar() throws SQLException {
        try (Connection conexion = conectar();
             var sentencia = conexion.createStatement()) {
            sentencia.execute("TRUNCATE identidad.usuario CASCADE");
        }
    }

    @Test
    @DisplayName("buscarVigente devuelve el más reciente no usado y nunca el ya usado")
    void buscarVigenteDevuelveElMasRecienteNoUsado() {
        UsuarioId usuarioId = crearUsuario();
        CodigoAcceso antiguo = codigo(usuarioId, TipoCodigo.RECUPERAR, "hash-antiguo",
                AHORA.minus(Duration.ofHours(2)), null);
        CodigoAcceso nuevo = codigo(usuarioId, TipoCodigo.RECUPERAR, "hash-nuevo",
                AHORA.minus(Duration.ofMinutes(30)), null);
        repositorio.guardar(antiguo);
        repositorio.guardar(nuevo);

        CodigoAcceso vigente = repositorio.buscarVigente(usuarioId, TipoCodigo.RECUPERAR)
                .orElseThrow();

        assertAll(
                () -> assertEquals(nuevo.id(), vigente.id()),
                () -> assertEquals("hash-nuevo", vigente.hash()),
                () -> assertEquals(TipoCodigo.RECUPERAR, vigente.tipo()),
                () -> assertEquals(AHORA.minus(Duration.ofMinutes(30)), vigente.creadoEn()),
                () -> assertTrue(vigente.usadoEn().isEmpty()));

        // Se marca usado el más nuevo: ahora el vigente es el anterior no usado.
        repositorio.guardar(marcadoUsado(nuevo, AHORA.minus(Duration.ofMinutes(5))));
        assertEquals(antiguo.id(),
                repositorio.buscarVigente(usuarioId, TipoCodigo.RECUPERAR)
                        .orElseThrow().id());

        // Y si también se usa el anterior, ya no hay ninguno de ese tipo.
        repositorio.guardar(marcadoUsado(antiguo, AHORA.minus(Duration.ofMinutes(4))));
        assertTrue(repositorio.buscarVigente(usuarioId, TipoCodigo.RECUPERAR).isEmpty());
    }

    @Test
    @DisplayName("buscarVigente no mezcla tipos ni usuarios")
    void buscarVigenteNoMezclaTiposNiUsuarios() {
        UsuarioId usuarioA = crearUsuario();
        UsuarioId usuarioB = crearUsuario();
        repositorio.guardar(codigo(usuarioA, TipoCodigo.LOGIN, "hash-login-a",
                AHORA.minus(Duration.ofMinutes(10)), null));
        repositorio.guardar(codigo(usuarioB, TipoCodigo.RECUPERAR, "hash-recuperar-b",
                AHORA.minus(Duration.ofMinutes(5)), null));

        assertAll(
                () -> assertTrue(repositorio.buscarVigente(usuarioA, TipoCodigo.RECUPERAR)
                        .isEmpty()),
                () -> assertEquals("hash-login-a",
                        repositorio.buscarVigente(usuarioA, TipoCodigo.LOGIN)
                                .orElseThrow().hash()),
                () -> assertTrue(repositorio.buscarVigente(usuarioB, TipoCodigo.LOGIN)
                        .isEmpty()));
    }

    @Test
    @DisplayName("invalidarAnteriores marca usado (no borra) y deja de verlos buscarVigente")
    void invalidarAnterioresMarcaUsadoSinBorrar() throws SQLException {
        UsuarioId usuarioId = crearUsuario();
        UsuarioId otroUsuario = crearUsuario();
        CodigoAcceso primero = codigo(usuarioId, TipoCodigo.RECUPERAR, "hash-1",
                AHORA.minus(Duration.ofHours(3)), null);
        CodigoAcceso segundo = codigo(usuarioId, TipoCodigo.RECUPERAR, "hash-2",
                AHORA.minus(Duration.ofHours(1)), null);
        CodigoAcceso deOtroTipo = codigo(usuarioId, TipoCodigo.LOGIN, "hash-login",
                AHORA.minus(Duration.ofHours(1)), null);
        CodigoAcceso deOtraPersona = codigo(otroUsuario, TipoCodigo.RECUPERAR, "hash-otro",
                AHORA.minus(Duration.ofHours(1)), null);
        repositorio.guardar(primero);
        repositorio.guardar(segundo);
        repositorio.guardar(deOtroTipo);
        repositorio.guardar(deOtraPersona);

        repositorio.invalidarAnteriores(usuarioId, TipoCodigo.RECUPERAR, AHORA);

        assertAll(
                // Las dos filas siguen ahí: se marcaron, no se borraron.
                () -> assertEquals(4, contarCodigos()),
                () -> assertEquals(2, contarUsados(usuarioId, TipoCodigo.RECUPERAR)),
                () -> assertEquals(AHORA, unicoInstant(
                        "SELECT usado_en FROM identidad.codigo_acceso WHERE id = ?",
                        primero.id().valor())),
                () -> assertEquals(AHORA, unicoInstant(
                        "SELECT usado_en FROM identidad.codigo_acceso WHERE id = ?",
                        segundo.id().valor())),
                // Otro tipo y otra persona no se tocan.
                () -> assertTrue(repositorio.buscarVigente(usuarioId, TipoCodigo.RECUPERAR)
                        .isEmpty()),
                () -> assertEquals(deOtroTipo.id(),
                        repositorio.buscarVigente(usuarioId, TipoCodigo.LOGIN)
                                .orElseThrow().id()),
                () -> assertEquals(deOtraPersona.id(),
                        repositorio.buscarVigente(otroUsuario, TipoCodigo.RECUPERAR)
                                .orElseThrow().id()));
    }

    @Test
    @DisplayName("contarEnviados cuenta la ventana de 1 h y la de 24 h con fechas pasadas")
    void contarEnviadosRespetaLasVentanas() {
        UsuarioId usuarioId = crearUsuario();
        Instant[] creados = {
                AHORA.minus(Duration.ofMinutes(10)),
                AHORA.minus(Duration.ofMinutes(50)),
                AHORA.minus(Duration.ofHours(2)),
                AHORA.minus(Duration.ofHours(23)),
                AHORA.minus(Duration.ofHours(25))
        };
        for (int i = 0; i < creados.length; i++) {
            repositorio.guardar(codigo(usuarioId, TipoCodigo.LOGIN, "hash-" + i, creados[i], null));
        }

        assertAll(
                () -> assertEquals(2, repositorio.contarEnviados(
                        usuarioId, TipoCodigo.LOGIN, AHORA.minus(Duration.ofHours(1)))),
                () -> assertEquals(4, repositorio.contarEnviados(
                        usuarioId, TipoCodigo.LOGIN, AHORA.minus(Duration.ofHours(24)))),
                () -> assertEquals(0, repositorio.contarEnviados(
                        usuarioId, TipoCodigo.RECUPERAR, AHORA.minus(Duration.ofHours(24)))));
    }

    @Test
    @DisplayName("se guarda el hash del código, nunca el código en claro")
    void seGuardaElHashNoElCodigo() throws SQLException {
        UsuarioId usuarioId = crearUsuario();
        String codigoEnClaro = "482913";
        String hash = huella(codigoEnClaro);
        CodigoAcceso codigo = codigo(usuarioId, TipoCodigo.VERIFICAR_CORREO, hash,
                AHORA.minus(Duration.ofMinutes(1)), null);

        repositorio.guardar(codigo);
        String guardado = unicoTexto(
                "SELECT hash FROM identidad.codigo_acceso WHERE id = ?", codigo.id().valor());

        assertAll(
                () -> assertEquals(hash, guardado),
                () -> assertFalse(guardado.contains(codigoEnClaro)),
                () -> assertFalse(guardado.contains("482913")));
    }

    @Test
    @DisplayName("el tipo viaja por nombre y un valor fuera del catálogo lo rechaza el CHECK")
    void elTipoViajaPorNombreYLaBaseRechazaOtro() throws SQLException {
        UsuarioId usuarioId = crearUsuario();
        CodigoAcceso codigo = codigo(usuarioId, TipoCodigo.AUTORIZAR_ACCESO, "hash-autorizar",
                AHORA, null);
        repositorio.guardar(codigo);

        assertEquals("AUTORIZAR_ACCESO", unicoTexto(
                "SELECT tipo FROM identidad.codigo_acceso WHERE id = ?", codigo.id().valor()));

        SQLException error = assertThrows(PSQLException.class,
                () -> insertarConTipoInvalido(usuarioId, "TIPO_QUE_NO_EXISTE"));
        PSQLException violacion = (PSQLException) error;
        assertAll(
                () -> assertEquals("23514", violacion.getSQLState()),
                () -> assertEquals("chk_codigo_acceso_tipo",
                        violacion.getServerErrorMessage().getConstraint()));
    }

    @Test
    @DisplayName("los intentos y el vencimiento vuelven igual (microsegundos incluidos)")
    void losIntentosYElVencimientoVuelvenIguales() {
        UsuarioId usuarioId = crearUsuario();
        CodigoAcceso codigo = CodigoAcceso.reconstruir(
                CodigoId.generar(), usuarioId, TipoCodigo.VERIFICAR_TELEFONO, "hash-intentos",
                AHORA.plus(Duration.ofMinutes(10)), null, 3, AHORA);
        repositorio.guardar(codigo);

        CodigoAcceso leido = repositorio.buscarVigente(usuarioId, TipoCodigo.VERIFICAR_TELEFONO)
                .orElseThrow();

        assertAll(
                () -> assertEquals(3, leido.intentos()),
                () -> assertEquals(AHORA, leido.creadoEn()),
                () -> assertEquals(AHORA.plus(Duration.ofMinutes(10)), leido.expiraEn()),
                () -> assertEquals(codigo.id(), leido.id()));
    }

    @Test
    @DisplayName("una copia obsoleta ya no puede reabrir un código usado: falla (156 + 158)")
    void guardarNoReabreUnCodigoYaUsado() {
        UsuarioId usuarioId = crearUsuario();
        CodigoAcceso codigo = CodigoAcceso.reconstruir(CodigoId.generar(), usuarioId,
                TipoCodigo.RECUPERAR, "hash-que-no-se-reabre",
                AHORA.plus(Duration.ofMinutes(10)), null, 0, AHORA.minus(Duration.ofMinutes(1)));
        repositorio.guardar(codigo); // versión 0
        // Copia leída antes de usarlo: para el objeto, todavía sirve.
        CodigoAcceso obsoleto = repositorio.buscarVigente(usuarioId, TipoCodigo.RECUPERAR)
                .orElseThrow();
        assertTrue(obsoleto.usadoEn().isEmpty());

        // Camino real del dominio: validar marca usado_en.
        codigo.validar("hash-que-no-se-reabre", AHORA);
        repositorio.guardar(codigo); // versión 1

        // Decisión 158: la copia obsoleta se rechaza antes de tocar la fila.
        assertThrows(ConcurrenciaEnConflicto.class, () -> repositorio.guardar(obsoleto));

        assertAll(
                () -> assertEquals(1, contarUsados(usuarioId, TipoCodigo.RECUPERAR)),
                () -> assertTrue(repositorio.buscarVigente(usuarioId, TipoCodigo.RECUPERAR)
                        .isEmpty()),
                () -> assertEquals(AHORA, unicoInstant(
                        "SELECT usado_en FROM identidad.codigo_acceso WHERE id = ?",
                        codigo.id().valor())));
    }

    @Test
    @DisplayName("un código leído antes de usarse no puede reabrirse: falla (decisión 158)")
    void unCodigoObsoletoNoSeReabre() {
        UsuarioId usuarioId = crearUsuario();
        CodigoAcceso codigo = codigo(usuarioId, TipoCodigo.LOGIN, "hash-obsoleto-158",
                AHORA.minus(Duration.ofMinutes(1)), null);
        repositorio.guardar(codigo); // versión 0

        CodigoAcceso copiaVieja = repositorio.buscarVigente(usuarioId, TipoCodigo.LOGIN)
                .orElseThrow();
        CodigoAcceso copiaNueva = repositorio.buscarVigente(usuarioId, TipoCodigo.LOGIN)
                .orElseThrow();

        copiaNueva.validar("hash-obsoleto-158", AHORA);
        repositorio.guardar(copiaNueva); // versión 1

        assertThrows(ConcurrenciaEnConflicto.class, () -> repositorio.guardar(copiaVieja));

        assertAll(
                () -> assertEquals(AHORA, unicoInstant(
                        "SELECT usado_en FROM identidad.codigo_acceso WHERE id = ?",
                        codigo.id().valor())),
                () -> assertTrue(repositorio.buscarVigente(usuarioId, TipoCodigo.LOGIN)
                        .isEmpty(), "guardar reabrió un código usado"));
    }

    @Test
    @DisplayName("los intentos nunca retroceden al guardar una copia vieja (decisión 156)")
    void losIntentosNoRetroceden() {
        UsuarioId usuarioId = crearUsuario();
        CodigoAcceso conTres = CodigoAcceso.reconstruir(CodigoId.generar(), usuarioId,
                TipoCodigo.LOGIN, "hash-con-tres", AHORA.plus(Duration.ofMinutes(10)),
                null, 3, AHORA.minus(Duration.ofMinutes(1)));
        repositorio.guardar(conTres);

        // El mismo código con un conteo anterior (por ejemplo, leído antes de dos fallos).
        CodigoAcceso obsoletoConUno = CodigoAcceso.reconstruir(conTres.id(), usuarioId,
                conTres.tipo(), conTres.hash(), conTres.expiraEn(), null, 1, conTres.creadoEn());
        repositorio.guardar(obsoletoConUno);

        assertAll(
                () -> assertEquals(3, unicoEntero(
                        "SELECT intentos FROM identidad.codigo_acceso WHERE id = ?",
                        conTres.id().valor())),
                () -> assertEquals(3, repositorio.buscarVigente(usuarioId, TipoCodigo.LOGIN)
                        .orElseThrow().intentos()));
    }

    @Test
    @DisplayName("un código nuevo se guarda abierto y sin intentos")
    void unCodigoNuevoSeGuardaAbierto() {
        UsuarioId usuarioId = crearUsuario();
        CodigoAcceso nuevo = codigo(usuarioId, TipoCodigo.VERIFICAR_CORREO, "hash-nuevo-abierto",
                AHORA.minus(Duration.ofMinutes(1)), null);

        repositorio.guardar(nuevo);

        CodigoAcceso leido = repositorio.buscarVigente(usuarioId, TipoCodigo.VERIFICAR_CORREO)
                .orElseThrow();
        assertAll(
                () -> assertEquals(nuevo.id(), leido.id()),
                () -> assertTrue(leido.usadoEn().isEmpty()),
                () -> assertEquals(0, leido.intentos()));
    }

    @Test
    @DisplayName("creadoEn y expiraEn del código viajan truncados a microsegundos (decisión 157)")
    void elCodigoSeGuardaConMicrosegundos() throws SQLException {
        UsuarioId usuarioId = crearUsuario();
        CodigoAcceso codigo = CodigoAcceso.reconstruir(CodigoId.generar(), usuarioId,
                TipoCodigo.LOGIN, "hash-nanosegundos",
                NANOS.plus(Duration.ofMinutes(10)), null, 0, NANOS);
        repositorio.guardar(codigo);

        CodigoAcceso leido = repositorio.buscarVigente(usuarioId, TipoCodigo.LOGIN)
                .orElseThrow();
        assertAll(
                // .123456789 se trunca, no se redondea a .123457.
                () -> assertEquals(NANOS_MICROS, leido.creadoEn()),
                () -> assertEquals(NANOS_MICROS.plus(Duration.ofMinutes(10)), leido.expiraEn()),
                () -> assertEquals(NANOS_MICROS, unicoInstant(
                        "SELECT creado_en FROM identidad.codigo_acceso WHERE id = ?",
                        codigo.id().valor())),
                () -> assertEquals(NANOS_MICROS.plus(Duration.ofMinutes(10)), unicoInstant(
                        "SELECT expira_en FROM identidad.codigo_acceso WHERE id = ?",
                        codigo.id().valor())));
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    private static CodigoAcceso codigo(UsuarioId usuarioId, TipoCodigo tipo, String hash,
                                       Instant creado, Instant usado) {
        return CodigoAcceso.reconstruir(CodigoId.generar(), usuarioId, tipo, hash,
                creado.plus(tipo.vigencia()), usado, 0, creado);
    }

    /** El mismo código con su fecha de uso: el id no cambia, así el guardado es un UPDATE. */
    private static CodigoAcceso marcadoUsado(CodigoAcceso origen, Instant usado) {
        return CodigoAcceso.reconstruir(origen.id(), origen.usuarioId(), origen.tipo(),
                origen.hash(), origen.expiraEn(), usado, origen.intentos(), origen.creadoEn());
    }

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

    private static void insertarConTipoInvalido(UsuarioId usuarioId, String tipo)
            throws SQLException {
        String sql = """
                INSERT INTO identidad.codigo_acceso (
                    id, usuario_id, tipo, hash, expira_en, intentos, creado_en
                ) VALUES (?, ?, ?, 'hash', ?, 0, ?)
                """;
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, UUID.randomUUID());
            sentencia.setObject(2, usuarioId.valor());
            sentencia.setString(3, tipo);
            sentencia.setObject(4, OffsetDateTime.ofInstant(
                    AHORA.plus(Duration.ofMinutes(10)), ZoneOffset.UTC));
            sentencia.setObject(5, OffsetDateTime.ofInstant(AHORA, ZoneOffset.UTC));
            sentencia.executeUpdate();
        }
    }

    private static int contarCodigos() throws SQLException {
        return contar("SELECT count(*) FROM identidad.codigo_acceso");
    }

    private static int contarUsados(UsuarioId usuarioId, TipoCodigo tipo) throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement("""
                     SELECT count(*) FROM identidad.codigo_acceso
                     WHERE usuario_id = ? AND tipo = ? AND usado_en IS NOT NULL
                     """)) {
            sentencia.setObject(1, usuarioId.valor());
            sentencia.setString(2, tipo.name());
            try (ResultSet filas = sentencia.executeQuery()) {
                filas.next();
                return filas.getInt(1);
            }
        }
    }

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

    private static Instant unicoInstant(String sql, Object parametro) throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, parametro);
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next(), "La consulta no devolvió filas: " + sql);
                return filas.getObject(1, OffsetDateTime.class).toInstant();
            }
        }
    }

    private static int unicoEntero(String sql, Object parametro) throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, parametro);
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next(), "La consulta no devolvió filas: " + sql);
                return filas.getInt(1);
            }
        }
    }

    /** SHA-256 en hexadecimal, igual que la aplicación hashea el código (docs/54 sección 6). */
    private static String huella(String codigo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(codigo.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Esta máquina no tiene SHA-256", imposible);
        }
    }
}
