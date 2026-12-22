package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.application.dobles.RelojFijo;
import mx.rutaluvianos.identidad.application.dobles.RepositorioRolesEnMemoria;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio.RepositorioIntentosLoginJpa;
import mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio.RepositorioSesionesJpa;
import mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio.RepositorioUsuariosJpa;
import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.UsuarioFila;
import mx.rutaluvianos.identidad.adapter.out.transaccion.TransaccionSpring;
import mx.rutaluvianos.identidad.application.caso.IniciarSesion;
import mx.rutaluvianos.identidad.application.dto.SesionIniciada;
import mx.rutaluvianos.identidad.application.dto.SolicitudInicio;
import mx.rutaluvianos.identidad.application.dto.TokenDeAcceso;
import mx.rutaluvianos.identidad.application.dto.VigenciasDelRefresco;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeRefresco;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.FamiliaDeSesiones;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Decisión 170 para la entrada: anotar el intento exitoso y guardar la sesión es
 * <strong>todo o nada</strong> (docs/56 §11).
 *
 * <p>Arranca JPA + Flyway + PostgreSQL 16 real (Testcontainers) y el {@link TransaccionSpring} de
 * verdad. Hace fallar el <strong>segundo</strong> guardado (la sesión) después de que el intento ya
 * se insertó: si la atomicidad funciona, no queda ni sesión ni intento y el cliente recibe el
 * error, no un token de una sesión que el servidor no conoce.</p>
 *
 * <p>Si Docker no responde, la clase se salta y el script la reporta como NO verificada.</p>
 */
@SpringBootTest(classes = SesionAtomicaTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class SesionAtomicaTest {

    private static final String CORREO = "maria@correo.com";
    private static final String TELEFONO = "7891234567";
    private static final String CONTRASENA = "contrasena-larga-2026";
    private static final String IP = "192.168.1.20";
    private static final String DISPOSITIVO = "Chrome en Android";
    private static final String TOKEN_DE_PRUEBA = "token-de-prueba-una-sola-vez";
    private static final Instant AHORA = Instant.parse("2026-12-05T10:00:00Z");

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
    @EntityScan(basePackageClasses = UsuarioFila.class)
    @Import({RepositorioUsuariosJpa.class, RepositorioSesionesJpa.class,
            RepositorioIntentosLoginJpa.class, TransaccionSpring.class})
    static class ConfiguracionDePrueba {

        @Bean
        RelojFijo reloj() {
            return new RelojFijo(AHORA);
        }

        @Bean
        HashFalso servicioHash() {
            return new HashFalso();
        }

        @Bean
        GeneradorRefrescoFijo generadorDeRefresco() {
            return new GeneradorRefrescoFijo(TOKEN_DE_PRUEBA);
        }

        @Bean
        EmisorDeTokensFijo emisorDeTokens() {
            return new EmisorDeTokensFijo();
        }

        /** En esta prueba nadie tiene roles: la entrada solo necesita el puerto para consultarlos. */
        @Bean
        RepositorioRoles repositorioRoles() {
            return new RepositorioRolesEnMemoria();
        }
    }

    @Autowired
    private RepositorioUsuariosJpa usuarios;

    @Autowired
    private RepositorioSesionesJpa sesiones;

    @Autowired
    private RepositorioIntentosLoginJpa intentos;

    @Autowired
    private Transaccion transaccion;

    @Autowired
    private ServicioHash servicioHash;

    @Autowired
    private Reloj reloj;

    @Autowired
    private GeneradorDeRefresco generadorDeRefresco;

    @Autowired
    private EmisorDeTokens emisorDeTokens;

    @Autowired
    private RepositorioRoles repositorioDeRoles;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void baseLimpia() {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
    }

    // ------------------------------------------------------------------
    // La prueba central: falla la sesión y no queda nada
    // ------------------------------------------------------------------

    @Test
    @DisplayName("170: si falla el guardado de la sesión, no queda ni sesión ni intento")
    void siFallaLaSesionNoQuedaNada() {
        usuarioActivoGuardado();
        RepositorioSesionesQueFalla sesionesQueFalla = new RepositorioSesionesQueFalla(sesiones);
        IniciarSesion caso = iniciarSesionCon(sesionesQueFalla);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> caso.ejecutar(solicitud()));

        assertAll(
                () -> assertEquals("fallo simulado al guardar la sesión", error.getMessage(),
                        "la excepción del segundo guardado se propaga; el cliente ve el 500"),
                () -> assertTrue(sesionesQueFalla.escribio(),
                        "la sesión sí llegó a escribir: el fallo es después de escribir"),
                () -> assertEquals(0, sesionesGuardadas(),
                        "quedó una sesión de una transacción que se revirtió"),
                () -> assertEquals(0, intentosRegistrados(),
                        "quedó el intento exitoso de una entrada que no terminó"));
    }

    @Test
    @DisplayName("170: una entrada correcta guarda la sesión y anota el intento (1 y 1)")
    void laEntradaCorrectaGuardaSesionEIntento() {
        UsuarioId usuarioId = usuarioActivoGuardado();

        SesionIniciada resultado = iniciarSesionCon(sesiones).ejecutar(solicitud());

        assertAll(
                () -> assertEquals(EstadoUsuario.ACTIVO, resultado.estado()),
                () -> assertEquals(TOKEN_DE_PRUEBA, resultado.tokenDeRefresco(),
                        "el refresco es el que se guarda hasheado"),
                () -> assertEquals(1, sesionesGuardadas()),
                () -> assertEquals(1, intentosRegistrados()),
                () -> assertEquals(Boolean.TRUE, jdbc.queryForObject(
                        "SELECT exito FROM identidad.intento_login", Boolean.class)),
                () -> assertFalse(jdbc.queryForObject(
                        "SELECT token_hash FROM identidad.sesion", String.class)
                        .contains(TOKEN_DE_PRUEBA),
                        "el refresco en claro no se guarda"),
                () -> assertTrue(sesiones.buscarPorId(resultado.sesionId()).orElseThrow()
                        .usuarioId().equals(usuarioId)));
    }

    // ------------------------------------------------------------------
    // Cableado y datos
    // ------------------------------------------------------------------

    private IniciarSesion iniciarSesionCon(RepositorioSesiones repositorioDeSesiones) {
        return new IniciarSesion(usuarios, repositorioDeSesiones, intentos, repositorioDeRoles,
                servicioHash, generadorDeRefresco, emisorDeTokens,
                new VigenciasDelRefresco(Duration.ofHours(12), Duration.ofDays(30)),
                reloj, transaccion, new mx.rutaluvianos.identidad.application.dobles.SinSegundoPaso(),
                new mx.rutaluvianos.identidad.application.soporte.OperacionAuditadaTransaccional(
                        new mx.rutaluvianos.identidad.application.dobles.LibretaEnMemoria().transaccion(),
                        evento -> { }));
    }

    private UsuarioId usuarioActivoGuardado() {
        Usuario usuario = Usuario.registrar(UsuarioId.generar(),
                new NombrePersona("María", "López Ramírez"),
                new Correo(CORREO),
                new Telefono(TELEFONO),
                new Contrasena(CONTRASENA),
                servicioHash.hash(CONTRASENA),
                null,
                false,
                AHORA);
        usuario.verificarCorreo(AHORA);
        usuario.confirmarTelefono(AHORA);
        usuario.activar(AHORA);
        usuarios.guardar(usuario);
        return usuario.id();
    }

    private static SolicitudInicio solicitud() {
        return new SolicitudInicio(CORREO, CONTRASENA, false, DISPOSITIVO, IP);
    }

    private int sesionesGuardadas() {
        Integer total = jdbc.queryForObject("SELECT count(*) FROM identidad.sesion", Integer.class);
        return total == null ? -1 : total;
    }

    private int intentosRegistrados() {
        Integer total = jdbc.queryForObject(
                "SELECT count(*) FROM identidad.intento_login", Integer.class);
        return total == null ? -1 : total;
    }

    // ------------------------------------------------------------------
    // Dobles
    // ------------------------------------------------------------------

    /**
     * Envuelve al repositorio real: la sesión se escribe de verdad dentro de la transacción y
     * después se lanza, para que el rollback tenga algo que deshacer.
     */
    static final class RepositorioSesionesQueFalla implements RepositorioSesiones {

        private final RepositorioSesiones real;
        private boolean escribio;

        RepositorioSesionesQueFalla(RepositorioSesiones real) {
            this.real = real;
        }

        @Override
        public void guardar(Sesion sesion) {
            real.guardar(sesion);
            escribio = true;
            throw new IllegalStateException("fallo simulado al guardar la sesión");
        }

        @Override
        public Optional<Sesion> buscarPorTokenHash(String tokenHash) {
            return real.buscarPorTokenHash(tokenHash);
        }

        @Override
        public void revocarTodasDe(UsuarioId usuarioId, Instant ahora) {
            real.revocarTodasDe(usuarioId, ahora);
        }

        @Override
        public void revocarTodasMenos(UsuarioId usuarioId, SesionId conservar, Instant ahora) {
            real.revocarTodasMenos(usuarioId, conservar, ahora);
        }

        @Override
        public Optional<Sesion> buscarPorId(SesionId id) {
            return real.buscarPorId(id);
        }

        @Override
        public void revocarFamilia(FamiliaDeSesiones familia, Instant ahora) {
            real.revocarFamilia(familia, ahora);
        }

        boolean escribio() {
            return escribio;
        }
    }

    static final class RelojFijo implements Reloj {

        private final Instant ahora;

        RelojFijo(Instant ahora) {
            this.ahora = ahora;
        }

        @Override
        public Instant ahora() {
            return ahora;
        }
    }

    static final class HashFalso implements ServicioHash {

        @Override
        public String hash(String valor) {
            return "hash:" + valor;
        }

        @Override
        public boolean coincide(String valor, String hash) {
            return hash(valor).equals(hash);
        }
    }

    static final class GeneradorRefrescoFijo implements GeneradorDeRefresco {

        private final String valor;

        GeneradorRefrescoFijo(String valor) {
            this.valor = valor;
        }

        @Override
        public String generar() {
            return valor;
        }
    }

    /** Acceso predecible: la firma de verdad la prueba el adaptador, aquí solo hace falta el valor. */
    static final class EmisorDeTokensFijo implements EmisorDeTokens {

        @Override
        public TokenDeAcceso emitir(SesionId sesionId, UsuarioId usuarioId, EstadoUsuario estado,
                List<AsignacionDeRol> roles, Instant emitidoEn) {
            return new TokenDeAcceso("jwt-de-prueba", emitidoEn.plus(Duration.ofMinutes(15)));
        }

        @Override
        public TokenDeAcceso emitirConSegundoPaso(SesionId sesionId, UsuarioId usuarioId,
                EstadoUsuario estado, List<AsignacionDeRol> roles, Instant emitidoEn,
                mx.rutaluvianos.identidad.domain.estado.ViaDelSegundoPaso via) {
            return emitir(sesionId, usuarioId, estado, roles, emitidoEn);
        }

        @Override
        public TokenDeAcceso emitirIntermedio(UsuarioId usuarioId, boolean recordarme,
                String dispositivo, Instant emitidoEn) {
            return new TokenDeAcceso("intermedio-de-prueba", emitidoEn.plus(Duration.ofMinutes(10)));
        }

        @Override
        public TokenDeAcceso emitirIntermedioDeCambioDeContrasena(UsuarioId usuarioId, Instant emitidoEn) {
            return new TokenDeAcceso("intermedio-de-cambio-de-prueba", emitidoEn.plus(Duration.ofMinutes(10)));
        }
    }
}
