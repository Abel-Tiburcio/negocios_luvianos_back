package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.UsuarioFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.UsuarioRolFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio.RepositorioRolesJpa;
import mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio.RepositorioUsuariosJpa;
import mx.rutaluvianos.identidad.domain.estado.EstadoRol;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;
import mx.rutaluvianos.identidad.domain.error.RolYaAsignado;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.PermisosPorRol;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * El adaptador de roles contra un PostgreSQL 16 real (docs/69 §4 y §9, paso 4).
 *
 * <p>La migración la prueba {@link MigracionV4Test}; aquí se prueba el <strong>mapeador y las
 * consultas</strong>, que es donde se pierden datos en silencio: ida y vuelta de los once datos,
 * traducción del rol a su código, las dos consultas con su filtro de vigencia y el bloqueo optimista.</p>
 *
 * <p>Si Docker no responde, {@code @Testcontainers(disabledWithoutDocker = true)} salta la clase: nunca
 * se reporta como aprobada una prueba que no corrió (docs/56 §8).</p>
 */
@SpringBootTest(classes = RolesRepositorioTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class RolesRepositorioTest {

    private static final Instant DESDE = Instant.parse("2026-03-01T10:00:00.123456Z");
    private static final Instant AHORA = DESDE.plusSeconds(3600);
    private static final UUID NEGOCIO = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID OTRO_NEGOCIO =
            UUID.fromString("99999999-8888-7777-6666-555555555555");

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
        // El esquema lo manda Flyway (V1 a V4); Hibernate solo valida.
        registro.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registro.add("spring.jpa.open-in-view", () -> "false");
    }

    /** Contexto mínimo: datasource + JPA + Flyway, sin levantar media aplicación. */
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = {UsuarioFila.class, UsuarioRolFila.class})
    @Import({RepositorioUsuariosJpa.class, RepositorioRolesJpa.class})
    static class ConfiguracionDePrueba {
    }

    @Autowired
    private RepositorioRolesJpa repositorio;

    @Autowired
    private RepositorioUsuariosJpa usuarios;

    @BeforeEach
    void limpiar() throws SQLException {
        try (Connection conexion = conectar();
             var sentencia = conexion.createStatement()) {
            sentencia.execute("TRUNCATE identidad.usuario CASCADE");
        }
    }

    // ------------------------------------------------------------------
    // Ida y vuelta
    // ------------------------------------------------------------------

    @Test
    @DisplayName("guarda y lee de vuelta los once datos de una asignación de negocio")
    void guardaYLeeTodosLosCampos() {
        UsuarioId persona = usuarioActivo("roles-ida@correo.com");
        UUID asignador = UUID.randomUUID();
        AsignacionDeRolId id = AsignacionDeRolId.generar();
        AsignacionDeRol original = AsignacionDeRol.asignar(
                id, persona, NEGOCIO, Rol.ENCARGADO, asignador, DESDE, DESDE.plusSeconds(86400));

        repositorio.guardar(original);
        AsignacionDeRol leida = repositorio.buscarPorId(id).orElseThrow();

        assertAll(
                () -> assertEquals(id, leida.id()),
                () -> assertEquals(persona, leida.usuarioId()),
                () -> assertEquals(NEGOCIO, leida.negocioId().orElseThrow()),
                () -> assertEquals(Rol.ENCARGADO, leida.rol()),
                () -> assertEquals(EstadoRol.ACTIVO, leida.estado()),
                () -> assertEquals(DESDE, leida.desde()),
                () -> assertEquals(DESDE.plusSeconds(86400), leida.hasta().orElseThrow()),
                () -> assertEquals(asignador, leida.asignadoPor().orElseThrow()),
                () -> assertEquals(DESDE, leida.creadoEn()),
                () -> assertEquals(DESDE, leida.actualizadoEn()),
                () -> assertEquals(0L, leida.version(), "la primera escritura deja la versión en cero"));
    }

    @Test
    @DisplayName("un rol de plataforma se guarda sin negocio y vuelve igual")
    void guardaUnRolDePlataforma() {
        UsuarioId persona = usuarioActivo("roles-admin@correo.com");
        AsignacionDeRolId id = AsignacionDeRolId.generar();

        repositorio.guardar(AsignacionDeRol.asignar(id, persona, null, Rol.ADMIN, null, DESDE, null));
        AsignacionDeRol leida = repositorio.buscarPorId(id).orElseThrow();

        assertAll(
                () -> assertTrue(leida.negocioId().isEmpty()),
                () -> assertTrue(leida.hasta().isEmpty(), "sin hasta = indefinido"),
                () -> assertTrue(leida.asignadoPor().isEmpty(), "lo dio el sistema"),
                () -> assertEquals(Rol.ADMIN, leida.rol()),
                () -> assertTrue(leida.estaVigente(AHORA)));
    }

    @Test
    @DisplayName("el rol viaja a la base en su código de negocio (dueno), no en mayúsculas")
    void elRolSeGuardaEnMinusculas() throws SQLException {
        UsuarioId persona = usuarioActivo("roles-codigo@correo.com");
        AsignacionDeRolId id = AsignacionDeRolId.generar();

        repositorio.guardar(AsignacionDeRol.asignar(id, persona, NEGOCIO, Rol.DUENO, null, DESDE, null));

        assertEquals("dueno", unicoTexto(
                "SELECT rol FROM identidad.usuario_rol WHERE id = ?", id.valor()));
    }

    @Test
    @DisplayName("buscarPorId devuelve vacío cuando no hay nada, en vez de lanzar")
    void buscarPorIdVacio() {
        assertTrue(repositorio.buscarPorId(AsignacionDeRolId.generar()).isEmpty());
    }

    // ------------------------------------------------------------------
    // vigentesDe
    // ------------------------------------------------------------------

    @Test
    @DisplayName("vigentesDe trae las ACTIVO y deja fuera las revocadas y las vencidas")
    void vigentesDeFiltraPorEstadoYFecha() {
        UsuarioId persona = usuarioActivo("roles-vigentes@correo.com");

        AsignacionDeRol dueno = AsignacionDeRol.asignar(AsignacionDeRolId.generar(), persona,
                NEGOCIO, Rol.DUENO, null, DESDE, null);
        AsignacionDeRol repartidor = AsignacionDeRol.asignar(AsignacionDeRolId.generar(), persona,
                null, Rol.REPARTIDOR, null, DESDE, null);
        AsignacionDeRol revocada = AsignacionDeRol.asignar(AsignacionDeRolId.generar(), persona,
                OTRO_NEGOCIO, Rol.ENCARGADO, null, DESDE, null);
        AsignacionDeRol vencida = AsignacionDeRol.asignar(AsignacionDeRolId.generar(), persona,
                OTRO_NEGOCIO, Rol.EMPLEADO, null, DESDE.minusSeconds(7200), DESDE.minusSeconds(60));
        AsignacionDeRol futura = AsignacionDeRol.asignar(AsignacionDeRolId.generar(), persona,
                OTRO_NEGOCIO, Rol.DUENO, null, AHORA.plusSeconds(3600), null);

        for (AsignacionDeRol asignacion : List.of(dueno, repartidor, revocada, vencida, futura)) {
            repositorio.guardar(asignacion);
        }
        revocada.revocar(AHORA);
        repositorio.guardar(revocada);

        List<Rol> vigentes = repositorio.vigentesDe(persona, AHORA).stream()
                .map(AsignacionDeRol::rol)
                .toList();

        assertAll(
                () -> assertEquals(2, vigentes.size(), "solo dueño y repartidor valen ahora"),
                () -> assertTrue(vigentes.contains(Rol.DUENO)),
                () -> assertTrue(vigentes.contains(Rol.REPARTIDOR)),
                () -> assertFalse(vigentes.contains(Rol.ENCARGADO), "la revocada no vale"),
                () -> assertFalse(vigentes.contains(Rol.EMPLEADO), "la vencida no vale"),
                () -> assertEquals(3, repositorio.vigentesDe(persona, AHORA.plusSeconds(7201)).size(),
                        "a esa hora ya vale también la que empezaba dentro de dos"),
                () -> assertTrue(repositorio.vigentesDe(UsuarioId.generar(), AHORA).isEmpty(),
                        "otra persona no tiene nada"));
    }

    @Test
    @DisplayName("con un rol de negocio vigente, puedeVender pasa a true (decisión 139, de punta a punta)")
    void puedeVenderDePuntaAPunta() {
        UsuarioId persona = usuarioActivo("roles-vender@correo.com");
        Usuario usuario = usuarios.buscarPorId(persona).orElseThrow();

        assertFalse(usuario.puedeVender(
                PermisosPorRol.hayRolDeNegocioVigente(repositorio.vigentesDe(persona, AHORA), AHORA)));

        repositorio.guardar(AsignacionDeRol.asignar(AsignacionDeRolId.generar(), persona,
                NEGOCIO, Rol.DUENO, null, DESDE, null));

        assertTrue(usuario.puedeVender(
                PermisosPorRol.hayRolDeNegocioVigente(repositorio.vigentesDe(persona, AHORA), AHORA)));
    }

    // ------------------------------------------------------------------
    // deUnNegocio
    // ------------------------------------------------------------------

    @Test
    @DisplayName("deUnNegocio no mezcla negocios y no devuelve revocados")
    void deUnNegocioNoMezcla() {
        UsuarioId ana = usuarioActivo("roles-ana@correo.com");
        UsuarioId beto = usuarioActivo("roles-beto@correo.com");

        repositorio.guardar(AsignacionDeRol.asignar(AsignacionDeRolId.generar(), ana,
                NEGOCIO, Rol.DUENO, null, DESDE, null));
        repositorio.guardar(AsignacionDeRol.asignar(AsignacionDeRolId.generar(), beto,
                NEGOCIO, Rol.ENCARGADO, null, DESDE, null));
        repositorio.guardar(AsignacionDeRol.asignar(AsignacionDeRolId.generar(), beto,
                OTRO_NEGOCIO, Rol.DUENO, null, DESDE, null));
        AsignacionDeRol revocada = AsignacionDeRol.asignar(AsignacionDeRolId.generar(), ana,
                NEGOCIO, Rol.EMPLEADO, null, DESDE.minusSeconds(7200), null);
        repositorio.guardar(revocada);
        revocada.revocar(AHORA);
        repositorio.guardar(revocada);

        List<AsignacionDeRol> enNegocio = repositorio.deUnNegocio(NEGOCIO, AHORA);
        List<AsignacionDeRol> enOtro = repositorio.deUnNegocio(OTRO_NEGOCIO, AHORA);

        assertAll(
                () -> assertEquals(2, enNegocio.size(), "dueño y encargado; el empleado está revocado"),
                () -> assertTrue(enNegocio.stream().allMatch(
                        asignacion -> NEGOCIO.equals(asignacion.negocioId().orElseThrow()))),
                () -> assertEquals(1, enOtro.size()),
                () -> assertEquals(Rol.DUENO, enOtro.getFirst().rol()),
                () -> assertEquals(beto, enOtro.getFirst().usuarioId()),
                () -> assertTrue(repositorio.deUnNegocio(UUID.randomUUID(), AHORA).isEmpty()),
                () -> assertTrue(repositorio.deUnNegocio(null, AHORA).isEmpty()));
    }

    // ------------------------------------------------------------------
    // revocarTodasDe (regla 8)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("revocarTodasDe cierra todas las vigentes, las deja REVOCADO y cuenta cuántas tocó")
    void revocarTodasDe() throws SQLException {
        UsuarioId persona = usuarioActivo("roles-baja@correo.com");
        UsuarioId otra = usuarioActivo("roles-intacta@correo.com");

        repositorio.guardar(AsignacionDeRol.asignar(AsignacionDeRolId.generar(), persona,
                NEGOCIO, Rol.DUENO, null, DESDE, null));
        repositorio.guardar(AsignacionDeRol.asignar(AsignacionDeRolId.generar(), persona,
                null, Rol.REPARTIDOR, null, DESDE, null));
        repositorio.guardar(AsignacionDeRol.asignar(AsignacionDeRolId.generar(), otra,
                NEGOCIO, Rol.DUENO, null, DESDE, null));

        int revocadas = repositorio.revocarTodasDe(persona, AHORA);

        assertAll(
                () -> assertEquals(2, revocadas),
                () -> assertTrue(repositorio.vigentesDe(persona, AHORA).isEmpty()),
                () -> assertEquals(1, repositorio.vigentesDe(otra, AHORA).size(),
                        "la baja de una persona no toca los roles de otra"),
                () -> assertEquals(2, unicoEntero(
                        "SELECT count(*) FROM identidad.usuario_rol WHERE usuario_id = ?",
                        persona.valor()), "ninguna de sus dos filas se borra"),
                () -> assertEquals(0, repositorio.revocarTodasDe(persona, AHORA.plusSeconds(60)),
                        "la segunda vez ya no hay nada que cerrar"));
    }

    @Test
    @DisplayName("tras revocarTodasDe, las filas siguen ahí con su hasta: no se borró nada")
    void revocarNoBorraLaFila() throws SQLException {
        UsuarioId persona = usuarioActivo("roles-historial@correo.com");
        repositorio.guardar(AsignacionDeRol.asignar(AsignacionDeRolId.generar(), persona,
                NEGOCIO, Rol.DUENO, null, DESDE, null));

        repositorio.revocarTodasDe(persona, AHORA);

        assertAll(
                () -> assertEquals(1, unicoEntero(
                        "SELECT count(*) FROM identidad.usuario_rol WHERE usuario_id = ?", persona.valor())),
                () -> assertEquals("REVOCADO", unicoTexto(
                        "SELECT estado FROM identidad.usuario_rol WHERE usuario_id = ?", persona.valor())),
                () -> assertTrue(unicoTimestamp(
                        "SELECT hasta FROM identidad.usuario_rol WHERE usuario_id = ?",
                        persona.valor()).isPresent()));
    }

    // ------------------------------------------------------------------
    // Regla 6 y bloqueo optimista
    // ------------------------------------------------------------------

    @Test
    @DisplayName("regla 6 en la base: el segundo rol ACTIVO igual se traduce a RolYaAsignado, no a 500")
    void elDuplicadoEsErrorDeNegocio() {
        UsuarioId persona = usuarioActivo("roles-duplicado@correo.com");

        repositorio.guardar(AsignacionDeRol.asignar(AsignacionDeRolId.generar(), persona,
                NEGOCIO, Rol.ENCARGADO, null, DESDE, null));

        assertThrows(RolYaAsignado.class, () -> repositorio.guardar(
                AsignacionDeRol.asignar(AsignacionDeRolId.generar(), persona,
                        NEGOCIO, Rol.ENCARGADO, null, DESDE.plusSeconds(60), null)));
    }

    @Test
    @DisplayName("guardar dos veces la misma asignación actualiza: revocar es un UPDATE")
    void guardarDosVecesActualiza() {
        UsuarioId persona = usuarioActivo("roles-revocar@correo.com");
        AsignacionDeRolId id = AsignacionDeRolId.generar();
        repositorio.guardar(AsignacionDeRol.asignar(id, persona, NEGOCIO, Rol.EMPLEADO, null,
                DESDE, null));

        AsignacionDeRol leida = repositorio.buscarPorId(id).orElseThrow();
        leida.revocar(AHORA);
        repositorio.guardar(leida);

        AsignacionDeRol despues = repositorio.buscarPorId(id).orElseThrow();

        assertAll(
                () -> assertEquals(EstadoRol.REVOCADO, despues.estado()),
                () -> assertEquals(AHORA, despues.hasta().orElseThrow()),
                () -> assertEquals(AHORA, despues.actualizadoEn()),
                () -> assertEquals(DESDE, despues.creadoEn(), "la creación no se mueve"),
                () -> assertEquals(1L, despues.version(), "la escritura subió la versión"));
    }

    @Test
    @DisplayName("dos copias de la misma asignación: la segunda no pisa la revocación de la primera")
    void unaCopiaObsoletaNoPisa() {
        UsuarioId persona = usuarioActivo("roles-conflicto@correo.com");
        AsignacionDeRolId id = AsignacionDeRolId.generar();
        repositorio.guardar(AsignacionDeRol.asignar(id, persona, NEGOCIO, Rol.ENCARGADO, null,
                DESDE, null));

        AsignacionDeRol primera = repositorio.buscarPorId(id).orElseThrow();
        AsignacionDeRol segunda = repositorio.buscarPorId(id).orElseThrow();

        primera.revocar(AHORA);
        repositorio.guardar(primera);

        assertThrows(ConcurrenciaEnConflicto.class, () -> repositorio.guardar(segunda));
    }

    // ------------------------------------------------------------------
    // Apoyo
    // ------------------------------------------------------------------

    /** Crea un usuario ACTIVO (con sus dos verificaciones) y devuelve su id. */
    private UsuarioId usuarioActivo(String correo) {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement("""
                     INSERT INTO identidad.usuario (
                         id, correo, telefono, nombre, apellidos, estado,
                         correo_verificado_en, telefono_verificado_en, creado_en, actualizado_en
                     ) VALUES (?, ?, ?, 'Persona', 'De Prueba', 'ACTIVO', ?, ?, ?, ?)
                     """)) {
            UUID id = UUID.randomUUID();
            OffsetDateTime momento = OffsetDateTime.ofInstant(DESDE, ZoneOffset.UTC);
            sentencia.setObject(1, id);
            sentencia.setString(2, correo);
            sentencia.setString(3, "+52" + id.toString().replaceAll("[^0-9]", "").substring(0, 10));
            sentencia.setObject(4, momento);
            sentencia.setObject(5, momento);
            sentencia.setObject(6, momento);
            sentencia.setObject(7, momento);
            sentencia.executeUpdate();
            return new UsuarioId(id);
        } catch (SQLException error) {
            throw new IllegalStateException("No se pudo crear el usuario de prueba", error);
        }
    }

    private static Connection conectar() throws SQLException {
        return DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static String unicoTexto(String sql, UUID parametro) throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, parametro);
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next(), "La consulta no devolvió filas: " + sql);
                return filas.getString(1);
            }
        }
    }

    private static int unicoEntero(String sql, UUID parametro) throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, parametro);
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next(), "La consulta no devolvió filas: " + sql);
                return filas.getInt(1);
            }
        }
    }

    private static java.util.Optional<Instant> unicoTimestamp(String sql, UUID parametro)
            throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, parametro);
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next(), "La consulta no devolvió filas: " + sql);
                OffsetDateTime valor = filas.getObject(1, OffsetDateTime.class);
                return valor == null ? java.util.Optional.empty()
                        : java.util.Optional.of(valor.toInstant());
            }
        }
    }
}
