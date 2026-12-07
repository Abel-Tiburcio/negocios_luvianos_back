package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.application.dobles.RelojFijo;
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

import mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio.RepositorioCodigosJpa;
import mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio.RepositorioUsuariosJpa;
import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.UsuarioFila;
import mx.rutaluvianos.identidad.adapter.out.transaccion.TransaccionSpring;
import mx.rutaluvianos.identidad.application.caso.ConfirmarTelefono;
import mx.rutaluvianos.identidad.application.caso.VerificarCorreo;
import mx.rutaluvianos.identidad.application.dto.ResultadoVerificacion;
import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.valor.CodigoId;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.CodigoAgotado;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;

/**
 * La prueba central de la decisión 170: verificar correo o teléfono es <strong>todo o nada</strong>
 * (docs/56 §11).
 *
 * <p>Arranca el contexto real de persistencia (JPA + Flyway + PostgreSQL 16 de Testcontainers),
 * cablea los casos de uso con los repositorios de verdad y el {@link TransaccionSpring} de verdad,
 * y hace fallar el <strong>segundo</strong> guardado (el del usuario) después de que la fila del
 * código ya se escribió. Si la atomicidad funciona, el rollback deja el código <strong>sin
 * usar</strong>: la persona puede reintentar con el mismo código. Antes de la decisión 170 el
 * código se guardaba en su propia transacción y quedaba quemado aunque la verificación no se
 * hubiera hecho.</p>
 *
 * <p>También comprueba lo contrario: un <strong>intento fallido</strong> sí tiene que quedar
 * contado en la base. Por eso el contador se guarda fuera de la transacción que revierte el error;
 * si no, cinco tiros de fuerza bruta nunca agotarían el código.</p>
 *
 * <p>Si Docker no responde, la clase se salta: nunca se reporta como aprobada una prueba que no
 * corrió (docs/56 §8).</p>
 */
@SpringBootTest(classes = VerificacionAtomicaTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class VerificacionAtomicaTest {

    private static final String CORREO = "maria@correo.com";
    private static final String TELEFONO = "7891234567";
    private static final String CONTRASENA = "contrasena-larga-2026";
    private static final Instant AHORA = Instant.parse("2026-12-05T10:00:00Z");
    private static final String CODIGO = "123456";
    private static final String CODIGO_MALO = "000000";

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
    @Import({RepositorioUsuariosJpa.class, RepositorioCodigosJpa.class,
            TransaccionSpring.class})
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
        PublicadorFalso publicador() {
            return new PublicadorFalso();
        }
    }

    @Autowired
    private RepositorioUsuarios usuarios;

    @Autowired
    private RepositorioCodigos codigos;

    @Autowired
    private Transaccion transaccion;

    @Autowired
    private ServicioHash servicioHash;

    @Autowired
    private Reloj reloj;

    @Autowired
    private PublicadorEventos publicador;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void baseLimpia() {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
    }

    // ------------------------------------------------------------------
    // La prueba central: falla el segundo guardado y el código no queda usado
    // ------------------------------------------------------------------

    @Test
    @DisplayName("170: si falla el guardado del usuario, el código de correo no queda usado")
    void siFallaElUsuarioElCodigoDeCorreoNoQuedaUsado() {
        UsuarioId usuarioId = usuarioGuardado();
        sembrarCodigo(usuarioId, TipoCodigo.VERIFICAR_CORREO, CODIGO);

        RepositorioUsuariosQueFalla usuariosQueFalla = new RepositorioUsuariosQueFalla(usuarios);
        VerificarCorreo caso = verificarCorreoCon(usuariosQueFalla);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> caso.ejecutar(new Correo(CORREO), CODIGO));

        assertAll(
                () -> assertEquals("fallo simulado al guardar el usuario", error.getMessage(),
                        "la excepción del segundo guardado se propaga; el cliente ve el 500"),
                () -> assertTrue(usuariosQueFalla.escribio(),
                        "el usuario sí llegó a escribir: el fallo es después de escribir"),
                () -> assertNull(codigoUsadoEn(),
                        "el código quedó quemado aunque la verificación no se hizo"),
                () -> assertNull(correoVerificadoEn(),
                        "el usuario no puede quedar verificado a medias"),
                () -> assertEquals(0, intentosDelCodigo(), "el intento no era fallido"));
    }

    @Test
    @DisplayName("170: si falla el guardado del usuario, el código de teléfono no queda usado")
    void siFallaElUsuarioElCodigoDeTelefonoNoQuedaUsado() {
        UsuarioId usuarioId = usuarioGuardado();
        sembrarCodigo(usuarioId, TipoCodigo.VERIFICAR_TELEFONO, CODIGO);

        RepositorioUsuariosQueFalla usuariosQueFalla = new RepositorioUsuariosQueFalla(usuarios);
        ConfirmarTelefono caso = confirmarTelefonoCon(usuariosQueFalla);

        assertThrows(IllegalStateException.class,
                () -> caso.ejecutar(new Telefono(TELEFONO), CODIGO));

        assertAll(
                () -> assertTrue(usuariosQueFalla.escribio()),
                () -> assertNull(codigoUsadoEn(),
                        "el código de SMS quedó quemado sin confirmar el teléfono"),
                () -> assertNull(telefonoVerificadoEn()),
                () -> assertEquals(0, intentosDelCodigo()));
    }

    // ------------------------------------------------------------------
    // El camino bueno
    // ------------------------------------------------------------------

    @Test
    @DisplayName("170: verificar con éxito marca el código usado y al usuario, en una sola transacción")
    void elCaminoBuenoGuardaCodigoYUsuario() {
        UsuarioId usuarioId = usuarioGuardado();
        sembrarCodigo(usuarioId, TipoCodigo.VERIFICAR_CORREO, CODIGO);

        ResultadoVerificacion resultado = verificarCorreoCon(usuarios)
                .ejecutar(new Correo(CORREO), CODIGO);

        assertAll(
                () -> assertEquals(EstadoUsuario.PENDIENTE, resultado.estado()),
                () -> assertNotNull(codigoUsadoEn(), "el código tiene que quedar usado"),
                () -> assertNotNull(correoVerificadoEn(), "el usuario tiene que quedar verificado"),
                () -> assertNull(telefonoVerificadoEn(), "el teléfono todavía no"),
                () -> assertTrue(((PublicadorFalso) publicador).publicaciones() > 0,
                        "los eventos salen después del commit"));
    }

    // ------------------------------------------------------------------
    // El contador de intentos NO se revierte con el error
    // ------------------------------------------------------------------

    @Test
    @DisplayName("170: cinco códigos equivocados quedan contados y agotan el código")
    void losIntentosFallidosSeConfirmanAunqueLaVerificacionFalle() {
        UsuarioId usuarioId = usuarioGuardado();
        sembrarCodigo(usuarioId, TipoCodigo.VERIFICAR_CORREO, CODIGO);
        VerificarCorreo caso = verificarCorreoCon(usuarios);

        for (int intento = 1; intento <= 5; intento++) {
            int esperado = intento;
            assertThrows(CodigoInvalido.class,
                    () -> caso.ejecutar(new Correo(CORREO), CODIGO_MALO));
            assertEquals(esperado, intentosDelCodigo(),
                    "el intento fallido se perdió: la fuerza bruta nunca se agotaría");
        }

        assertAll(
                () -> assertThrows(CodigoAgotado.class,
                        () -> caso.ejecutar(new Correo(CORREO), CODIGO)),
                () -> assertNull(correoVerificadoEn()),
                () -> assertNull(codigoUsadoEn()));
    }

    // ------------------------------------------------------------------
    // Cableado y datos
    // ------------------------------------------------------------------

    private VerificarCorreo verificarCorreoCon(RepositorioUsuarios repositorioDeUsuarios) {
        return new VerificarCorreo(repositorioDeUsuarios, codigos, servicioHash, reloj,
                publicador, transaccion);
    }

    private ConfirmarTelefono confirmarTelefonoCon(RepositorioUsuarios repositorioDeUsuarios) {
        return new ConfirmarTelefono(repositorioDeUsuarios, codigos, servicioHash, reloj,
                publicador, transaccion);
    }

    private UsuarioId usuarioGuardado() {
        Usuario usuario = Usuario.registrar(UsuarioId.generar(),
                new NombrePersona("María", "López Ramírez"),
                new Correo(CORREO),
                new Telefono(TELEFONO),
                new Contrasena(CONTRASENA),
                servicioHash.hash(CONTRASENA),
                null,
                false,
                AHORA);
        usuarios.guardar(usuario);
        return usuario.id();
    }

    private void sembrarCodigo(UsuarioId usuarioId, TipoCodigo tipo, String codigo) {
        codigos.guardar(CodigoAcceso.generar(CodigoId.generar(), usuarioId, tipo,
                servicioHash.hash(codigo), AHORA));
    }

    private java.sql.Timestamp codigoUsadoEn() {
        return jdbc.queryForObject(
                "SELECT usado_en FROM identidad.codigo_acceso", java.sql.Timestamp.class);
    }

    private int intentosDelCodigo() {
        Integer intentos = jdbc.queryForObject(
                "SELECT intentos FROM identidad.codigo_acceso", Integer.class);
        return intentos == null ? -1 : intentos;
    }

    private java.sql.Timestamp correoVerificadoEn() {
        return jdbc.queryForObject(
                "SELECT correo_verificado_en FROM identidad.usuario", java.sql.Timestamp.class);
    }

    private java.sql.Timestamp telefonoVerificadoEn() {
        return jdbc.queryForObject(
                "SELECT telefono_verificado_en FROM identidad.usuario", java.sql.Timestamp.class);
    }

    // ------------------------------------------------------------------
    // Dobles
    // ------------------------------------------------------------------

    /**
     * Envuelve al repositorio real: el usuario se escribe <strong>de verdad</strong> dentro de la
     * transacción y después se lanza. Así el rollback tiene algo que deshacer y la prueba no puede
     * pasar solo porque nunca se escribió nada.
     */
    static final class RepositorioUsuariosQueFalla implements RepositorioUsuarios {

        private final RepositorioUsuarios real;
        private boolean escribio;

        RepositorioUsuariosQueFalla(RepositorioUsuarios real) {
            this.real = real;
        }

        @Override
        public Optional<Usuario> buscarPorCorreo(Correo correo) {
            return real.buscarPorCorreo(correo);
        }

        @Override
        public Optional<Usuario> buscarPorTelefono(Telefono telefono) {
            return real.buscarPorTelefono(telefono);
        }

        @Override
        public Optional<Usuario> buscarPorId(UsuarioId id) {
            return real.buscarPorId(id);
        }

        @Override
        public void guardar(Usuario usuario) {
            real.guardar(usuario);
            escribio = true;
            throw new IllegalStateException("fallo simulado al guardar el usuario");
        }

        @Override
        public boolean existeCorreo(Correo correo) {
            return real.existeCorreo(correo);
        }

        @Override
        public boolean existeTelefono(Telefono telefono) {
            return real.existeTelefono(telefono);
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

    /** Suficiente para distinguir el hash del código en claro en las aserciones. */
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

    static final class PublicadorFalso implements PublicadorEventos {

        private int publicaciones;

        @Override
        public void publicar(List<Object> eventos) {
            publicaciones++;
        }

        int publicaciones() {
            return publicaciones;
        }
    }
}
