package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import mx.rutaluvianos.identidad.adapter.out.persistencia.RepositorioUsuariosJpa;
import mx.rutaluvianos.identidad.adapter.out.persistencia.UsuarioJpa;
import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.DatosPersistidosUsuario;
import mx.rutaluvianos.identidad.domain.Dinero;
import mx.rutaluvianos.identidad.domain.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.NivelConfianza;
import mx.rutaluvianos.identidad.domain.NombrePersona;
import mx.rutaluvianos.identidad.domain.Telefono;
import mx.rutaluvianos.identidad.domain.Usuario;
import mx.rutaluvianos.identidad.domain.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;
import mx.rutaluvianos.identidad.domain.error.CorreoYaRegistrado;
import mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado;

/**
 * Pruebas del adaptador de persistencia contra un PostgreSQL 16 real (docs/56 seccion 6).
 *
 * <p>El mapeador es donde se pierden datos en silencio: por eso estas pruebas guardan y leen
 * de vuelta los 25 campos, comprueban los casos especiales ({@code citext}, indice parcial de
 * telefono, enum por nombre, {@code timestamptz}, hash de contrasena) y dejan que la base
 * rechace una fila incoherente que el dominio nunca produciria.</p>
 *
 * <p>Si Docker no responde, {@code @Testcontainers(disabledWithoutDocker = true)} salta la
 * clase: nunca se reporta como aprobada una prueba que no corrio (docs/56 seccion 8).</p>
 */
@SpringBootTest(classes = UsuarioRepositorioTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class UsuarioRepositorioTest {

    private static final String TELEFONO = "+52" + "5512345678";
    private static final String OTRO_TELEFONO = "+52" + "5598765432";
    private static final String HASH_ARGON2 =
            "$argon2id$v=19$m=65536,t=3,p=4$c2FsdGFlbmp1bm8$hashDePruebaNoReal";
    private static final String HASH_NUEVO =
            "$argon2id$v=19$m=65536,t=3,p=4$b3Ryb3NhbHQ$hashNuevoDePruebaNoReal";

    private static final Instant CREADO = Instant.parse("2026-05-01T12:34:56.123456Z");
    private static final Instant ACTUALIZADO = Instant.parse("2026-05-02T08:00:00.500000Z");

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
        // decision 149: Flyway y JPA apuntan al mismo esquema que la migracion.
        registro.add("spring.flyway.schemas", () -> "identidad");
        registro.add("spring.flyway.default-schema", () -> "identidad");
        // La V1 crea las tablas; Hibernate no debe inventar un esquema paralelo.
        registro.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registro.add("spring.jpa.open-in-view", () -> "false");
    }

    /** Contexto minimo: datasource + JPA + Flyway, sin levantar media aplicacion. */
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = UsuarioJpa.class)
    @Import(RepositorioUsuariosJpa.class)
    static class ConfiguracionDePrueba {
    }

    @Autowired
    private RepositorioUsuariosJpa repositorio;

    @Autowired
    private EntityManager em;

    @Autowired
    private PlatformTransactionManager transacciones;

    @BeforeEach
    void limpiar() throws SQLException {
        try (Connection conexion = conectar();
             var sentencia = conexion.createStatement()) {
            sentencia.execute("TRUNCATE identidad.usuario CASCADE");
        }
    }

    // ------------------------------------------------------------------
    // Ida y vuelta de los 25 campos
    // ------------------------------------------------------------------

    @Test
    @DisplayName("guarda y lee de vuelta los 25 campos, uno por uno")
    void guardaYLeeTodosLosCampos() {
        // SUSPENDIDO es el unico estado que puede traer suspensionEn/Motivo (decision 138);
        // una BAJA no puede convivir con esos datos, asi que la baja se prueba aparte.
        DatosPersistidosUsuario datos = new DatosPersistidosUsuario(
                UsuarioId.generar(),
                new NombrePersona("María Fernanda", "López Ramírez"),
                new Correo("maria.lopez@correo.com"),
                new Telefono(TELEFONO),
                HASH_ARGON2,
                CREADO.plusSeconds(60),
                CREADO.plusSeconds(120),
                EstadoUsuario.SUSPENDIDO,
                NivelConfianza.PREFERENTE,
                27,
                Dinero.pesos("12345.67"),
                new BigDecimal("4.75"),
                LocalDate.of(1990, 5, 17),
                true,
                CREADO,
                ACTUALIZADO,
                CREADO.plusSeconds(180),
                new Correo("maria.nueva@correo.com"),
                CREADO.plusSeconds(240),
                null,
                null,
                CREADO.plusSeconds(300),
                "Documentos vencidos",
                null,
                null);

        repositorio.guardar(Usuario.reconstruir(datos));

        Usuario leido = repositorio.buscarPorId(datos.id()).orElseThrow();

        assertAll(
                () -> assertEquals(datos.id(), leido.id()),
                () -> assertEquals(datos.nombre(), leido.nombre()),
                () -> assertEquals(datos.correo(), leido.correo()),
                () -> assertEquals(datos.telefono(), leido.telefono()),
                () -> assertEquals(datos.contrasenaHash(), leido.contrasenaHash()),
                () -> assertEquals(datos.correoVerificadoEn(), leido.correoVerificadoEn().orElse(null)),
                () -> assertEquals(datos.telefonoVerificadoEn(), leido.telefonoVerificadoEn().orElse(null)),
                () -> assertEquals(datos.estado(), leido.estado()),
                () -> assertEquals(datos.nivelConfianza(), leido.nivelConfianza()),
                () -> assertEquals(datos.pedidosEntregados(), leido.pedidosEntregados()),
                () -> assertEquals(datos.montoCompradoTotal(), leido.montoCompradoTotal()),
                () -> assertEquals(datos.calificacionInterna(), leido.calificacionInterna().orElse(null)),
                () -> assertEquals(datos.fechaNacimiento(), leido.fechaNacimiento().orElse(null)),
                () -> assertEquals(datos.aceptaMarketing(), leido.aceptaMarketing()),
                () -> assertEquals(datos.creadoEn(), leido.creadoEn()),
                () -> assertEquals(datos.actualizadoEn(), leido.actualizadoEn()),
                () -> assertEquals(datos.contrasenaActualizadaEn(),
                        leido.contrasenaActualizadaEn().orElse(null)),
                () -> assertEquals(datos.correoPendiente(), leido.correoPendiente().orElse(null)),
                () -> assertEquals(datos.correoPendienteVerificacionEn(),
                        leido.correoPendienteVerificacionEn().orElse(null)),
                () -> assertEquals(datos.bloqueadoEn(), leido.bloqueadoEn().orElse(null)),
                () -> assertEquals(datos.bloqueoMotivo(), leido.bloqueoMotivo().orElse(null)),
                () -> assertEquals(datos.suspensionEn(), leido.suspensionEn().orElse(null)),
                () -> assertEquals(datos.suspensionMotivo(), leido.suspensionMotivo().orElse(null)),
                () -> assertEquals(datos.bajaEn(), leido.bajaEn().orElse(null)),
                () -> assertEquals(datos.bajaMotivo(), leido.bajaMotivo().orElse(null)));
    }

    @Test
    @DisplayName("un PENDIENTE mínimo (sin fechas ni hash de contraseña) vuelve igual")
    void guardaYLeeUnPendienteMinimo() {
        UsuarioId id = UsuarioId.generar();
        DatosPersistidosUsuario datos = new DatosPersistidosUsuario(
                id,
                new NombrePersona("Ana", "Pérez"),
                new Correo("ana@correo.com"),
                new Telefono(TELEFONO),
                null,
                null,
                null,
                EstadoUsuario.PENDIENTE,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                CREADO,
                CREADO,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);

        repositorio.guardar(Usuario.reconstruir(datos));
        Usuario leido = repositorio.buscarPorId(id).orElseThrow();

        assertAll(
                () -> assertEquals(EstadoUsuario.PENDIENTE, leido.estado()),
                () -> assertNull(leido.contrasenaHash()),
                () -> assertTrue(leido.correoVerificadoEn().isEmpty()),
                () -> assertTrue(leido.telefonoVerificadoEn().isEmpty()),
                () -> assertTrue(leido.calificacionInterna().isEmpty()),
                () -> assertTrue(leido.fechaNacimiento().isEmpty()),
                () -> assertTrue(leido.correoPendiente().isEmpty()),
                () -> assertTrue(leido.bloqueadoEn().isEmpty()),
                () -> assertTrue(leido.suspensionEn().isEmpty()),
                () -> assertTrue(leido.bajaEn().isEmpty()),
                () -> assertEquals(Dinero.cero(), leido.montoCompradoTotal()),
                () -> assertEquals(CREADO, leido.creadoEn()),
                () -> assertEquals(CREADO, leido.actualizadoEn()));
    }

    @Test
    @DisplayName("un BLOQUEADO conserva fecha y motivo del bloqueo")
    void guardaYLeeUnBloqueado() {
        UsuarioId id = UsuarioId.generar();
        Usuario usuario = Usuario.reconstruir(new DatosPersistidosUsuario(
                id,
                new NombrePersona("Beto", "Ruiz"),
                new Correo("beto@correo.com"),
                new Telefono(TELEFONO),
                null,
                CREADO,
                CREADO,
                EstadoUsuario.BLOQUEADO,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                CREADO,
                ACTUALIZADO,
                null,
                null,
                null,
                ACTUALIZADO,
                "Orden judicial",
                null,
                null,
                null,
                null));

        repositorio.guardar(usuario);
        Usuario leido = repositorio.buscarPorId(id).orElseThrow();

        assertAll(
                () -> assertEquals(EstadoUsuario.BLOQUEADO, leido.estado()),
                () -> assertEquals(ACTUALIZADO, leido.bloqueadoEn().orElseThrow()),
                () -> assertEquals("Orden judicial", leido.bloqueoMotivo().orElseThrow()));
    }

    // ------------------------------------------------------------------
    // Correo, telefono e indices
    // ------------------------------------------------------------------

    @Test
    @DisplayName("existeCorreo y buscarPorCorreo no distinguen mayúsculas (citext)")
    void elCorreoNoDistingueMayusculas() throws SQLException {
        // El dominio normaliza a minúsculas, así que para probar citext de verdad se escribe
        // la fila en mayúsculas con SQL, como la habría dejado otra vía.
        insertarCrudo(UUID.randomUUID(), "ANA@Correo.com", OTRO_TELEFONO, "PENDIENTE");

        assertAll(
                () -> assertTrue(repositorio.existeCorreo(new Correo("ana@correo.com"))),
                () -> assertTrue(repositorio.existeCorreo(new Correo("ana@CORREO.COM"))),
                () -> assertEquals(new Correo("ana@correo.com"),
                        repositorio.buscarPorCorreo(new Correo("ANA@correo.com"))
                                .orElseThrow()
                                .correo()),
                () -> assertFalse(repositorio.existeCorreo(new Correo("otra@correo.com"))));
    }

    @Test
    @DisplayName("el índice parcial deja convivir una BAJA y un ACTIVO con el mismo teléfono")
    void telefonoCompartidoEntreBajaYActivo() {
        UsuarioId idBaja = UsuarioId.generar();
        Usuario baja = Usuario.reconstruir(new DatosPersistidosUsuario(
                idBaja,
                new NombrePersona("Baja", "Anterior"),
                new Correo("baja@correo.com"),
                new Telefono(TELEFONO),
                null,
                null,
                null,
                EstadoUsuario.BAJA,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                CREADO,
                ACTUALIZADO,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                ACTUALIZADO,
                "Baja voluntaria"));
        repositorio.guardar(baja);

        // docs/39 §3 bis: la búsqueda y la existencia por teléfono ignoran las bajas.
        assertAll(
                () -> assertTrue(repositorio.buscarPorTelefono(new Telefono(TELEFONO)).isEmpty()),
                () -> assertFalse(repositorio.existeTelefono(new Telefono(TELEFONO))));

        Usuario activo = Usuario.reconstruir(new DatosPersistidosUsuario(
                UsuarioId.generar(),
                new NombrePersona("Nueva", "Persona"),
                new Correo("nueva@correo.com"),
                new Telefono(TELEFONO),
                HASH_ARGON2,
                CREADO,
                CREADO,
                EstadoUsuario.ACTIVO,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                CREADO,
                CREADO,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null));
        repositorio.guardar(activo);

        // El índice parcial permitió las dos filas. Cada cuenta se recupera por su llave y el
        // teléfono compartido resuelve a la viva, nunca a la baja.
        assertAll(
                () -> assertEquals(2, contarFilas()),
                () -> assertEquals(activo.id(),
                        repositorio.buscarPorTelefono(new Telefono(TELEFONO)).orElseThrow().id()),
                () -> assertTrue(repositorio.existeTelefono(new Telefono(TELEFONO))),
                () -> assertEquals(baja.id(), repositorio.buscarPorId(idBaja).orElseThrow().id()),
                () -> assertEquals(ACTUALIZADO,
                        repositorio.buscarPorId(idBaja).orElseThrow().bajaEn().orElseThrow()),
                () -> assertEquals("Baja voluntaria",
                        repositorio.buscarPorId(idBaja).orElseThrow().bajaMotivo().orElseThrow()));
    }

    @Test
    @DisplayName("guardar dos veces la misma cuenta actualiza y no duplica")
    void guardarDosVecesActualiza() {
        UsuarioId id = UsuarioId.generar();
        Usuario primera = Usuario.reconstruir(new DatosPersistidosUsuario(
                id,
                new NombrePersona("Ana", "Pérez"),
                new Correo("ana@correo.com"),
                new Telefono(TELEFONO),
                null,
                null,
                null,
                EstadoUsuario.PENDIENTE,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                CREADO,
                CREADO,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null));
        repositorio.guardar(primera);

        Usuario segunda = Usuario.reconstruir(new DatosPersistidosUsuario(
                id,
                new NombrePersona("Ana María", "Pérez López"),
                new Correo("ana@correo.com"),
                new Telefono(TELEFONO),
                null,
                null,
                null,
                EstadoUsuario.PENDIENTE,
                NivelConfianza.CONFIABLE,
                4,
                Dinero.pesos("1500.00"),
                null,
                null,
                true,
                CREADO,
                ACTUALIZADO,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null));
        repositorio.guardar(segunda);

        Usuario leido = repositorio.buscarPorId(id).orElseThrow();

        assertAll(
                () -> assertEquals(1, contarFilas()),
                () -> assertEquals(new NombrePersona("Ana María", "Pérez López"), leido.nombre()),
                () -> assertEquals(NivelConfianza.CONFIABLE, leido.nivelConfianza()),
                () -> assertEquals(4, leido.pedidosEntregados()),
                () -> assertEquals(Dinero.pesos("1500.00"), leido.montoCompradoTotal()),
                () -> assertTrue(leido.aceptaMarketing()),
                () -> assertEquals(ACTUALIZADO, leido.actualizadoEn()));
    }

    // ------------------------------------------------------------------
    // Columnas especiales
    // ------------------------------------------------------------------

    @Test
    @DisplayName("la contraseña se guarda como hash y el valor en claro no aparece en la fila")
    void laContrasenaSeGuardaComoHash() throws SQLException {
        String enClaro = "ClaveSecretaQueNadieDebeVer123";
        UsuarioId id = UsuarioId.generar();
        repositorio.guardar(Usuario.reconstruir(new DatosPersistidosUsuario(
                id,
                new NombrePersona("Ana", "Pérez"),
                new Correo("ana@correo.com"),
                new Telefono(TELEFONO),
                HASH_ARGON2,
                CREADO,
                CREADO,
                EstadoUsuario.ACTIVO,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                CREADO,
                CREADO,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null)));

        String guardado = unicoTexto(
                "SELECT contrasena_hash FROM identidad.usuario WHERE id = ?", id.valor());

        assertAll(
                () -> assertEquals(HASH_ARGON2, guardado),
                () -> assertNotEquals(enClaro, guardado),
                () -> assertFalse(guardado.contains(enClaro)));
    }

    @Test
    @DisplayName("el estado viaja por nombre: en la fila aparece 'ACTIVO', no un número")
    void elEstadoViajaPorNombre() throws SQLException {
        UsuarioId id = UsuarioId.generar();
        repositorio.guardar(Usuario.reconstruir(new DatosPersistidosUsuario(
                id,
                new NombrePersona("Ana", "Pérez"),
                new Correo("ana@correo.com"),
                new Telefono(TELEFONO),
                HASH_ARGON2,
                CREADO,
                CREADO,
                EstadoUsuario.ACTIVO,
                NivelConfianza.FRECUENTE,
                3,
                Dinero.pesos("500.00"),
                null,
                null,
                false,
                CREADO,
                CREADO,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null)));

        String estado = unicoTexto(
                "SELECT estado FROM identidad.usuario WHERE id = ?", id.valor());
        short nivel = unicoShort(
                "SELECT nivel_confianza FROM identidad.usuario WHERE id = ?", id.valor());

        assertAll(
                () -> assertEquals("ACTIVO", estado),
                () -> assertNotEquals("1", estado),
                () -> assertEquals(2, nivel),
                () -> assertEquals(EstadoUsuario.ACTIVO,
                        repositorio.buscarPorId(id).orElseThrow().estado()));
    }

    @Test
    @DisplayName("un Instant con microsegundos vuelve idéntico (timestamptz)")
    void elInstantConservaLosMicrosegundos() {
        Instant conMicrosegundos = Instant.parse("2026-12-31T23:59:59.654321Z");
        UsuarioId id = UsuarioId.generar();
        repositorio.guardar(Usuario.reconstruir(new DatosPersistidosUsuario(
                id,
                new NombrePersona("Ana", "Pérez"),
                new Correo("ana@correo.com"),
                new Telefono(TELEFONO),
                null,
                conMicrosegundos,
                conMicrosegundos,
                EstadoUsuario.PENDIENTE,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                conMicrosegundos,
                conMicrosegundos,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null)));

        Usuario leido = repositorio.buscarPorId(id).orElseThrow();

        assertAll(
                () -> assertEquals(conMicrosegundos, leido.creadoEn()),
                () -> assertEquals(conMicrosegundos, leido.correoVerificadoEn().orElseThrow()),
                () -> assertEquals(conMicrosegundos, leido.actualizadoEn()));
    }

    @Test
    @DisplayName("un Instant con nanosegundos se trunca a microsegundos (decisión 153)")
    void elInstantSeTruncaAMicrosegundos() {
        // timestamptz guarda microsegundos. Sin truncar, PostgreSQL redondearía por su cuenta
        // (.654321789 -> .654322) y la ida y vuelta dejaría de ser predecible.
        Instant conNanosegundos = Instant.parse("2026-12-31T23:59:59.654321789Z");
        Instant esperado = Instant.parse("2026-12-31T23:59:59.654321Z");
        UsuarioId id = UsuarioId.generar();
        repositorio.guardar(Usuario.reconstruir(new DatosPersistidosUsuario(
                id,
                new NombrePersona("Ana", "Pérez"),
                new Correo("ana@correo.com"),
                new Telefono(TELEFONO),
                null,
                conNanosegundos,
                conNanosegundos,
                EstadoUsuario.PENDIENTE,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                conNanosegundos,
                conNanosegundos,
                conNanosegundos,
                null,
                conNanosegundos,
                conNanosegundos,
                null,
                null,
                null,
                null,
                null)));

        Usuario leido = repositorio.buscarPorId(id).orElseThrow();

        assertAll(
                () -> assertEquals(esperado, leido.creadoEn()),
                () -> assertEquals(esperado, leido.actualizadoEn()),
                () -> assertEquals(esperado, leido.correoVerificadoEn().orElseThrow()),
                () -> assertEquals(esperado, leido.contrasenaActualizadaEn().orElseThrow()),
                () -> assertEquals(esperado, leido.correoPendienteVerificacionEn().orElseThrow()),
                () -> assertEquals(esperado, leido.bloqueadoEn().orElseThrow()));
    }

    @Test
    @DisplayName("una BAJA con el marcador heredado '0000000000' se lee sin reventar (decisión 152)")
    void unaBajaConElMarcadorHeredadoSeLee() throws SQLException {
        // Fila escrita como la habría dejado la versión anterior del dominio, que guardaba solo
        // los diez ceros. El constructor normal de Telefono la rechaza, así que leerla sin lanzar
        // TelefonoInvalido depende del mapeador.
        UsuarioId id = UsuarioId.generar();
        insertarBajaCrudo(id.valor(), "vieja@correo.com", "0000000000");

        Usuario leido = repositorio.buscarPorId(id).orElseThrow();

        assertAll(
                () -> assertEquals(EstadoUsuario.BAJA, leido.estado()),
                () -> assertEquals(Telefono.anonimizado(), leido.telefono()),
                () -> assertEquals(ACTUALIZADO, leido.bajaEn().orElseThrow()));
    }

    // ------------------------------------------------------------------
    // Decisión 156: guardar no borra los cierres de una cuenta
    // ------------------------------------------------------------------

    @Test
    @DisplayName("una copia obsoleta ya no puede intentar borrar la baja: falla y la baja sigue (156 + 158)")
    void guardarNoBorraLaBaja() {
        Usuario pendiente = usuarioPendiente("ana@correo.com", TELEFONO);
        repositorio.guardar(pendiente);
        // Copia leída antes de la baja: para el objeto, la cuenta sigue viva.
        Usuario obsoleto = repositorio.buscarPorId(pendiente.id()).orElseThrow();

        pendiente.darDeBaja("Baja voluntaria", ACTUALIZADO);
        repositorio.guardar(pendiente);

        // Decisión 158: la escritura obsoleta se rechaza antes de tocar la fila; la 156 sigue
        // siendo el cinturón que conserva el cierre si el guardado llegara por otro camino.
        assertThrows(ConcurrenciaEnConflicto.class, () -> repositorio.guardar(obsoleto));

        Usuario leido = repositorio.buscarPorId(pendiente.id()).orElseThrow();
        assertAll(
                () -> assertEquals(EstadoUsuario.BAJA, leido.estado()),
                () -> assertEquals(ACTUALIZADO, leido.bajaEn().orElseThrow(),
                        "guardar borró la fecha de baja"),
                () -> assertEquals("Baja voluntaria", leido.bajaMotivo().orElseThrow()));
    }

    @Test
    @DisplayName("una copia obsoleta ya no puede intentar borrar el bloqueo: falla y el bloqueo sigue (156 + 158)")
    void guardarNoBorraElBloqueo() {
        Usuario pendiente = usuarioPendiente("beto@correo.com", TELEFONO);
        repositorio.guardar(pendiente);
        Usuario obsoleto = repositorio.buscarPorId(pendiente.id()).orElseThrow();

        pendiente.bloquear("Orden judicial", ACTUALIZADO);
        repositorio.guardar(pendiente);

        assertThrows(ConcurrenciaEnConflicto.class, () -> repositorio.guardar(obsoleto));

        Usuario leido = repositorio.buscarPorId(pendiente.id()).orElseThrow();
        assertAll(
                () -> assertEquals(EstadoUsuario.BLOQUEADO, leido.estado()),
                () -> assertEquals(ACTUALIZADO, leido.bloqueadoEn().orElseThrow(),
                        "guardar borró la fecha de bloqueo"),
                () -> assertEquals("Orden judicial", leido.bloqueoMotivo().orElseThrow()));
    }

    @Test
    @DisplayName("reactivar sí limpia la suspensión: se guarda ACTIVO sin suspension_en")
    void reactivarLimpiaLaSuspension() {
        // La suspensión es el único cierre reversible del dominio: por eso NO se conserva.
        UsuarioId id = UsuarioId.generar();
        Usuario suspendido = Usuario.reconstruir(new DatosPersistidosUsuario(
                id,
                new NombrePersona("Carla", "Soto"),
                new Correo("carla@correo.com"),
                new Telefono(TELEFONO),
                HASH_ARGON2,
                CREADO,
                CREADO,
                EstadoUsuario.SUSPENDIDO,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                CREADO,
                CREADO,
                null,
                null,
                null,
                null,
                null,
                CREADO,
                "Documentos vencidos",
                null,
                null));
        repositorio.guardar(suspendido);

        suspendido.reactivar(ACTUALIZADO);
        repositorio.guardar(suspendido);

        Usuario leido = repositorio.buscarPorId(id).orElseThrow();
        assertAll(
                () -> assertEquals(EstadoUsuario.ACTIVO, leido.estado()),
                () -> assertTrue(leido.suspensionEn().isEmpty()),
                () -> assertTrue(leido.suspensionMotivo().isEmpty()));
    }

    // ------------------------------------------------------------------
    // Decisión 158: bloqueo optimista con @Version
    // ------------------------------------------------------------------

    @Test
    @DisplayName("una escritura obsoleta falla con ConcurrenciaEnConflicto (decisión 158)")
    void unaEscrituraObsoletaFalla() {
        Usuario original = usuarioPendiente("ana@correo.com", TELEFONO);
        repositorio.guardar(original); // versión 0

        // Dos lecturas independientes: la misma versión 0, dos instancias.
        Usuario copiaA = repositorio.buscarPorId(original.id()).orElseThrow();
        Usuario copiaB = repositorio.buscarPorId(original.id()).orElseThrow();

        copiaB.verificarCorreo(ACTUALIZADO);
        repositorio.guardar(copiaB); // versión 1

        // copiaA se quedó en la versión 0: su UPDATE afecta cero filas.
        ConcurrenciaEnConflicto error = assertThrows(ConcurrenciaEnConflicto.class,
                () -> repositorio.guardar(copiaA));

        assertAll(
                () -> assertEquals(ConcurrenciaEnConflicto.MENSAJE, error.getMessage()),
                () -> assertEquals(1, contarFilas()),
                () -> assertEquals(1, unicoEntero(
                        "SELECT version FROM identidad.usuario WHERE id = ?", original.id().valor())));
    }

    @Test
    @DisplayName("una copia obsoleta no revierte contrasena_hash: la contraseña nueva sigue (158)")
    void unaCopiaObsoletaNoRevierteLaContrasena() throws SQLException {
        Usuario activo = usuarioActivo("ana@correo.com", HASH_ARGON2, "0.00");
        repositorio.guardar(activo); // versión 0

        Usuario copiaVieja = repositorio.buscarPorId(activo.id()).orElseThrow();
        Usuario copiaNueva = repositorio.buscarPorId(activo.id()).orElseThrow();

        // Cambio de contraseña legítimo sobre la copia fresca.
        copiaNueva.cambiarContrasena(HASH_NUEVO, ACTUALIZADO);
        repositorio.guardar(copiaNueva); // versión 1

        // La copia vieja (con el hash anterior) ya no puede escribir: falla.
        assertThrows(ConcurrenciaEnConflicto.class, () -> repositorio.guardar(copiaVieja));

        String enLaBase = unicoTexto(
                "SELECT contrasena_hash FROM identidad.usuario WHERE id = ?", activo.id().valor());
        assertAll(
                () -> assertEquals(HASH_NUEVO, enLaBase, "la contraseña vieja volvió a la base"),
                () -> assertNotEquals(HASH_ARGON2, enLaBase),
                () -> assertEquals(HASH_NUEVO,
                        repositorio.buscarPorId(activo.id()).orElseThrow().contrasenaHash()));
    }

    @Test
    @DisplayName("una copia obsoleta no baja monto_comprado_total: en la base sigue el monto alto (158)")
    void unaCopiaObsoletaNoBajaElMonto() {
        Usuario conQuinientos = usuarioActivo("ana@correo.com", HASH_ARGON2, "500.00");
        repositorio.guardar(conQuinientos); // versión 0

        Usuario copiaVieja = repositorio.buscarPorId(conQuinientos.id()).orElseThrow();
        Usuario copiaNueva = repositorio.buscarPorId(conQuinientos.id()).orElseThrow();

        // 500 + 500 = 1000: el monto sube (invariante 5); el nivel no cambia con umbrales vacíos.
        copiaNueva.registrarPedidoEntregado(Dinero.pesos("500.00"), ACTUALIZADO, Map.of());
        repositorio.guardar(copiaNueva); // versión 1

        // La copia vieja dice 500; guardarla bajaría el monto, así que debe fallar.
        assertThrows(ConcurrenciaEnConflicto.class, () -> repositorio.guardar(copiaVieja));

        assertAll(
                () -> assertEquals(Dinero.pesos("1000.00"),
                        repositorio.buscarPorId(conQuinientos.id()).orElseThrow()
                                .montoCompradoTotal(),
                        "el monto disminuyó al guardar una copia vieja"),
                () -> assertEquals(Dinero.pesos("1000.00"), new Dinero(unicoDecimal(
                        "SELECT monto_comprado_total FROM identidad.usuario WHERE id = ?",
                        conQuinientos.id().valor()))));
    }

    @Test
    @DisplayName("leer y volver a guardar sin otra escritura en medio no falla (158)")
    void guardarSinCambiosSigueFuncionando() throws SQLException {
        Usuario original = usuarioPendiente("ana@correo.com", TELEFONO);
        repositorio.guardar(original); // versión 0

        Usuario leido = repositorio.buscarPorId(original.id()).orElseThrow();

        assertDoesNotThrow(() -> repositorio.guardar(leido));

        // Un merge sin cambios no ensucia la fila: Hibernate no emite UPDATE y la versión no
        // cambia. Lo importante es que no se invente un conflicto contra uno mismo.
        Usuario despues = repositorio.buscarPorId(original.id()).orElseThrow();
        assertAll(
                () -> assertEquals(1, contarFilas()),
                () -> assertEquals(EstadoUsuario.PENDIENTE, despues.estado()),
                () -> assertEquals(new Correo("ana@correo.com"), despues.correo()),
                () -> assertEquals(0, unicoEntero(
                        "SELECT version FROM identidad.usuario WHERE id = ?", original.id().valor())));
    }

    // ------------------------------------------------------------------
    // Decisión 154: la violación de unicidad se traduce a error de negocio
    // ------------------------------------------------------------------

    @Test
    @DisplayName("un correo repetido lanza CorreoYaRegistrado, no un error de la base")
    void elCorreoRepetidoLanzaCorreoYaRegistrado() {
        repositorio.guardar(usuarioPendiente("ana@correo.com", TELEFONO));

        // Otra cuenta con el mismo correo, aunque cambie mayúsculas y teléfono.
        CorreoYaRegistrado error = assertThrows(CorreoYaRegistrado.class,
                () -> repositorio.guardar(usuarioPendiente("ANA@Correo.com", OTRO_TELEFONO)));

        assertAll(
                () -> assertEquals(1, contarFilas()),
                () -> assertFalse(error.getMessage().isBlank()));
    }

    @Test
    @DisplayName("un teléfono repetido entre cuentas vivas lanza TelefonoYaRegistrado")
    void elTelefonoRepetidoLanzaTelefonoYaRegistrado() {
        repositorio.guardar(usuarioPendiente("ana@correo.com", TELEFONO));

        TelefonoYaRegistrado error = assertThrows(TelefonoYaRegistrado.class,
                () -> repositorio.guardar(usuarioPendiente("beto@correo.com", TELEFONO)));

        assertAll(
                () -> assertEquals(1, contarFilas()),
                () -> assertFalse(error.getMessage().isBlank()));
    }

    // ------------------------------------------------------------------
    // La base como red de seguridad
    // ------------------------------------------------------------------

    @Test
    @DisplayName("un ACTIVO sin verificaciones revienta contra el CHECK de la base")
    void unActivoSinVerificacionesRevientaEnLaBase() {
        // El dominio no permite construir este usuario (lo rechaza en reconstruir), así que se
        // escribe la fila directamente: es exactamente el caso en que la base es la red de
        // seguridad (docs/56 §7). El fallo sale como PersistenceException de Hibernate al hacer
        // flush, con la PSQLException de PostgreSQL (SQLSTATE 23514) como causa raíz.
        UsuarioJpa fila = new UsuarioJpa();
        fila.setId(UUID.randomUUID());
        fila.setCorreo("activo.sin.verificar@correo.com");
        fila.setTelefono(OTRO_TELEFONO);
        fila.setNombre("Activo");
        fila.setApellidos("Sin Verificar");
        fila.setEstado(EstadoUsuario.ACTIVO);
        fila.setNivelConfianza((short) 0);
        fila.setPedidosEntregados(0);
        fila.setMontoCompradoTotal(new BigDecimal("0.00"));
        fila.setAceptaMarketing(false);
        fila.setCreadoEn(CREADO);
        fila.setActualizadoEn(CREADO);

        PersistenceException error = assertThrows(PersistenceException.class,
                () -> new TransactionTemplate(transacciones).executeWithoutResult(estado -> {
                    em.persist(fila);
                    em.flush();
                }));

        Throwable causa = error;
        while (causa.getCause() != null) {
            causa = causa.getCause();
        }
        Throwable raiz = causa;
        assertAll(
                () -> assertInstanceOf(PSQLException.class, raiz),
                () -> assertEquals("23514", ((PSQLException) raiz).getSQLState()),
                () -> assertEquals("chk_usuario_activo_verificado",
                        ((PSQLException) raiz).getServerErrorMessage().getConstraint()));
    }

    // ------------------------------------------------------------------
    // Utilidades de SQL crudo
    // ------------------------------------------------------------------

    private static Connection conectar() throws SQLException {
        return DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static int contarFilas() {
        try (Connection conexion = conectar();
             var sentencia = conexion.createStatement();
             ResultSet filas = sentencia.executeQuery("SELECT count(*) FROM identidad.usuario")) {
            filas.next();
            return filas.getInt(1);
        } catch (SQLException error) {
            throw new IllegalStateException("No se pudo contar la tabla usuario", error);
        }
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

    private static short unicoShort(String sql, Object parametro) throws SQLException {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, parametro);
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next(), "La consulta no devolvió filas: " + sql);
                return filas.getShort(1);
            }
        }
    }

    /** Un PENDIENTE mínimo con id nuevo: sirve para las pruebas de unicidad. */
    private static Usuario usuarioPendiente(String correo, String telefono) {
        return Usuario.reconstruir(new DatosPersistidosUsuario(
                UsuarioId.generar(),
                new NombrePersona("Prueba", "De Persistencia"),
                new Correo(correo),
                new Telefono(telefono),
                null,
                null,
                null,
                EstadoUsuario.PENDIENTE,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                CREADO,
                CREADO,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null));
    }

    /** Un ACTIVO mínimo y coherente (exige correo y teléfono verificados) con hash y monto. */
    private static Usuario usuarioActivo(String correo, String hash, String monto) {
        return Usuario.reconstruir(new DatosPersistidosUsuario(
                UsuarioId.generar(),
                new NombrePersona("Ana", "Pérez"),
                new Correo(correo),
                new Telefono(TELEFONO),
                hash,
                CREADO,
                CREADO,
                EstadoUsuario.ACTIVO,
                NivelConfianza.NUEVO,
                0,
                Dinero.pesos(monto),
                null,
                null,
                false,
                CREADO,
                ACTUALIZADO,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null));
    }

    private static int unicoEntero(String sql, Object parametro) {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, parametro);
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next(), "La consulta no devolvió filas: " + sql);
                return filas.getInt(1);
            }
        } catch (SQLException error) {
            throw new IllegalStateException("No se pudo leer " + sql, error);
        }
    }

    private static BigDecimal unicoDecimal(String sql, Object parametro) {
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, parametro);
            try (ResultSet filas = sentencia.executeQuery()) {
                assertTrue(filas.next(), "La consulta no devolvió filas: " + sql);
                return filas.getBigDecimal(1);
            }
        } catch (SQLException error) {
            throw new IllegalStateException("No se pudo leer " + sql, error);
        }
    }

    /** Inserta una BAJA completa (la base exige baja_en y baja_motivo) con el teléfono dado. */
    private static void insertarBajaCrudo(UUID id, String correo, String telefono)
            throws SQLException {
        String sql = """
                INSERT INTO identidad.usuario (
                    id, correo, telefono, nombre, apellidos, estado,
                    creado_en, actualizado_en, baja_en, baja_motivo
                ) VALUES (?, ?, ?, ?, ?, 'BAJA', ?, ?, ?, ?)
                """;
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, id);
            sentencia.setString(2, correo);
            sentencia.setString(3, telefono);
            sentencia.setString(4, "Cuenta");
            sentencia.setString(5, "Anterior");
            sentencia.setObject(6, java.time.OffsetDateTime.ofInstant(CREADO, java.time.ZoneOffset.UTC));
            sentencia.setObject(7,
                    java.time.OffsetDateTime.ofInstant(ACTUALIZADO, java.time.ZoneOffset.UTC));
            sentencia.setObject(8,
                    java.time.OffsetDateTime.ofInstant(ACTUALIZADO, java.time.ZoneOffset.UTC));
            sentencia.setString(9, "Baja voluntaria");
            sentencia.executeUpdate();
        }
    }

    /** Inserta una fila mínima en mayúsculas, como la dejaría otra vía (para probar citext). */
    private static void insertarCrudo(UUID id, String correo, String telefono, String estado)
            throws SQLException {
        String sql = """
                INSERT INTO identidad.usuario (
                    id, correo, telefono, nombre, apellidos, estado, creado_en, actualizado_en
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conexion = conectar();
             PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            sentencia.setObject(1, id);
            sentencia.setString(2, correo);
            sentencia.setString(3, telefono);
            sentencia.setString(4, "Ana");
            sentencia.setString(5, "De Prueba");
            sentencia.setString(6, estado);
            sentencia.setObject(7, java.time.OffsetDateTime.ofInstant(CREADO, java.time.ZoneOffset.UTC));
            sentencia.setObject(8, java.time.OffsetDateTime.ofInstant(CREADO, java.time.ZoneOffset.UTC));
            sentencia.executeUpdate();
        }
    }
}
