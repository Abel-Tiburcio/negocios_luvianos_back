package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.application.dobles.GeneradorCodigoFijo;
import mx.rutaluvianos.identidad.application.dobles.GeneradorIdFijo;
import mx.rutaluvianos.identidad.application.dobles.RelojFijo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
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
import mx.rutaluvianos.identidad.application.caso.RegistrarUsuario;
import mx.rutaluvianos.identidad.application.dto.SolicitudRegistro;
import mx.rutaluvianos.identidad.application.dto.UsuarioCreado;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorId;
import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * La prueba central de la decision 167: registrar es <strong>todo o nada</strong>.
 *
 * <p>Arranca el contexto real de persistencia (JPA + Flyway + PostgreSQL 16 de Testcontainers),
 * cablea {@link RegistrarUsuario} con los repositorios de verdad y el {@link TransaccionSpring}
 * de verdad, y hace fallar el <strong>segundo</strong> guardado (el del codigo) despues de que
 * la fila del codigo ya se inserto. Si la atomicidad funciona, el rollback se lleva las dos
 * filas: ni cuenta sin codigo, ni codigo huerfano. Antes de la decision 167 la cuenta
 * {@code PENDIENTE} quedaba guardada, el cliente recibia un 500 y al reintentar un 409 sin
 * poder activarla nunca.</p>
 *
 * <p>Si Docker no responde, la clase se salta: nunca se reporta como aprobada una prueba que no
 * corrio (docs/56 seccion 8).</p>
 */
@SpringBootTest(classes = RegistroAtomicoTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class RegistroAtomicoTest {

    private static final String CORREO = "maria@correo.com";
    private static final String TELEFONO = "7891234567";
    private static final String CONTRASENA = "contrasena-larga-2026";
    private static final LocalDate NACIMIENTO = LocalDate.of(1990, 5, 20);
    private static final Instant AHORA = Instant.parse("2026-12-05T10:00:00Z");
    private static final String CODIGO_EN_CLARO = "123456";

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

    /**
     * Contexto minimo: datasource + JPA + Flyway + los dos repositorios reales + el adaptador de
     * transacciones real. Los puertos que no son de base (reloj, hash, generadores, enviador,
     * publicador) van con dobles para que la prueba diga solo lo suyo.
     */
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = UsuarioFila.class)
    @Import({RepositorioUsuariosJpa.class, RepositorioCodigosJpa.class, TransaccionSpring.class})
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
        GeneradorIdFijo generadorId() {
            return new GeneradorIdFijo();
        }

        @Bean
        GeneradorCodigoFijo generadorCodigo() {
            return new GeneradorCodigoFijo();
        }

        @Bean
        EnviadorFalso enviador() {
            return new EnviadorFalso();
        }

        @Bean
        PublicadorFalso publicador() {
            return new PublicadorFalso();
        }
    }

    @Autowired
    private RepositorioUsuariosJpa usuarios;

    @Autowired
    private RepositorioCodigosJpa codigos;

    @Autowired
    private Transaccion transaccion;

    @Autowired
    private RelojFijo reloj;

    @Autowired
    private HashFalso servicioHash;

    @Autowired
    private GeneradorIdFijo generadorId;

    @Autowired
    private GeneradorCodigoFijo generadorCodigo;

    @Autowired
    private EnviadorFalso enviador;

    @Autowired
    private PublicadorFalso publicador;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void baseLimpia() {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        enviador.limpiar();
        publicador.limpiar();
    }

    // ------------------------------------------------------------------
    // La prueba central: el segundo guardado falla y no queda nada
    // ------------------------------------------------------------------

    @Test
    @DisplayName("167: si falla el guardado del código no queda la cuenta (rollback de las dos filas)")
    void siFallaElCodigoNoQuedaLaCuenta() {
        RepositorioCodigosQueFalla codigosQueFalla = new RepositorioCodigosQueFalla(codigos);
        RegistrarUsuario caso = registrarUsuarioCon(codigosQueFalla);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> caso.ejecutar(solicitud()));

        assertAll(
                () -> assertEquals("fallo simulado al guardar el codigo", error.getMessage(),
                        "la excepción del segundo guardado se propaga; el cliente ve el 500"),
                () -> assertTrue(codigosQueFalla.escribio(),
                        "el segundo guardado sí llegó a insertar el código: el fallo es después de escribir"),
                () -> assertEquals(0, cuentas(),
                        "quedó una cuenta PENDIENTE sin código: no hay todo o nada"),
                () -> assertEquals(0, codigosGuardados(),
                        "quedó el código de una cuenta que no existe"),
                () -> assertTrue(enviador.envios().isEmpty(),
                        "no se puede mandar un código de una transacción que se revirtió"));
    }

    @Test
    @DisplayName("167: tras el fallo se puede reintentar el registro (no queda un 409 envenenado)")
    void trasElFalloSePuedeReintentar() {
        RegistrarUsuario queFalla = registrarUsuarioCon(new RepositorioCodigosQueFalla(codigos));
        assertThrows(IllegalStateException.class, () -> queFalla.ejecutar(solicitud()));
        assertEquals(0, cuentas());

        // El mismo correo y el mismo teléfono vuelven a entrar: el rollback liberó la fila.
        UsuarioCreado creado = registrarUsuarioCon(codigos).ejecutar(solicitud());

        assertAll(
                () -> assertEquals(EstadoUsuario.PENDIENTE, creado.estado()),
                () -> assertEquals(1, cuentas()),
                () -> assertEquals(1, codigosGuardados()),
                () -> assertEquals(1, enviador.envios().size()));
    }

    // ------------------------------------------------------------------
    // El camino bueno: usuario y código, 1 y 1
    // ------------------------------------------------------------------

    @Test
    @DisplayName("167: el registro correcto deja usuario y código en la misma transacción (1 y 1)")
    void elRegistroCorrectoGuardaUsuarioYCodigo() {
        UsuarioCreado creado = registrarUsuarioCon(codigos).ejecutar(solicitud());

        CodigoAcceso codigo = codigos
                .buscarVigente(creado.id(), TipoCodigo.VERIFICAR_CORREO)
                .orElseThrow();

        assertAll(
                () -> assertEquals(1, cuentas()),
                () -> assertEquals(1, codigosGuardados()),
                () -> assertEquals(EstadoUsuario.PENDIENTE, creado.estado()),
                () -> assertTrue(usuarios.existeCorreo(new Correo(CORREO))),
                () -> assertEquals("hash:" + CODIGO_EN_CLARO, codigo.hash(),
                        "se guarda el hash, nunca el código en claro"),
                () -> assertEquals(List.of(CODIGO_EN_CLARO), enviador.envios(),
                        "el código en claro solo sale al enviador, ya con la transacción cerrada"),
                () -> assertEquals(reloj.ahora().plusSeconds(24 * 3600), codigo.expiraEn()));
    }

    // ------------------------------------------------------------------
    // Cableado
    // ------------------------------------------------------------------

    private RegistrarUsuario registrarUsuarioCon(RepositorioCodigos repositorioDeCodigos) {
        return new RegistrarUsuario(usuarios, repositorioDeCodigos, servicioHash, enviador, reloj,
                generadorId, generadorCodigo, publicador, transaccion);
    }

    private static SolicitudRegistro solicitud() {
        return new SolicitudRegistro("María", "López Ramírez", CORREO, TELEFONO, CONTRASENA,
                NACIMIENTO, false);
    }

    private int cuentas() {
        Integer total = jdbc.queryForObject("SELECT count(*) FROM identidad.usuario", Integer.class);
        return total == null ? -1 : total;
    }

    private int codigosGuardados() {
        Integer total = jdbc.queryForObject(
                "SELECT count(*) FROM identidad.codigo_acceso", Integer.class);
        return total == null ? -1 : total;
    }

    // ------------------------------------------------------------------
    // Doble que fuerza el fallo del segundo guardado
    // ------------------------------------------------------------------

    /**
     * Envuelve al repositorio real: el codigo se escribe <strong>de verdad</strong> dentro de la
     * transaccion y despues se lanza. Asi el rollback tiene algo que deshacer y la prueba no
     * puede pasar solo porque nunca se escribio nada.
     */
    static final class RepositorioCodigosQueFalla implements RepositorioCodigos {

        private final RepositorioCodigos real;
        private boolean escribio;

        RepositorioCodigosQueFalla(RepositorioCodigos real) {
            this.real = real;
        }

        @Override
        public Optional<CodigoAcceso> buscarVigente(UsuarioId usuarioId, TipoCodigo tipo) {
            return real.buscarVigente(usuarioId, tipo);
        }

        @Override
        public void guardar(CodigoAcceso codigo) {
            real.guardar(codigo);
            escribio = true;
            throw new IllegalStateException("fallo simulado al guardar el codigo");
        }

        @Override
        public void invalidarAnteriores(UsuarioId usuarioId, TipoCodigo tipo, Instant ahora) {
            real.invalidarAnteriores(usuarioId, tipo, ahora);
        }

        @Override
        public int contarEnviados(UsuarioId usuarioId, TipoCodigo tipo, Instant desde) {
            return real.contarEnviados(usuarioId, tipo, desde);
        }

        boolean escribio() {
            return escribio;
        }
    }

    // ------------------------------------------------------------------
    // Dobles de los puertos que no son de base
    // ------------------------------------------------------------------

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

    /** Suficiente para distinguir el hash del codigo en claro en las aserciones. */
    static final class HashFalso implements ServicioHash {

        @Override
        public String hash(String valor) {
            return "hash:" + valor;
        }

        @Override
        public boolean coincide(String valor, String hash) {
            return hash("hash:" + valor).equals(hash);
        }
    }

    static final class GeneradorIdFijo implements GeneradorId {

        @Override
        public UsuarioId generar() {
            return UsuarioId.generar();
        }
    }

    static final class GeneradorCodigoFijo implements GeneradorCodigo {

        @Override
        public String generar() {
            return CODIGO_EN_CLARO;
        }
    }

    /** No manda nada; guarda el codigo en claro que se habria enviado, para comprobarlo. */
    static final class EnviadorFalso implements EnviadorCodigo {

        private final List<String> envios = new ArrayList<>();

        @Override
        public void enviarPorCorreo(Correo destino, String codigo) {
            envios.add(codigo);
        }

        @Override
        public void enviarPorSms(Telefono destino, String codigo) {
            throw new AssertionError("el registro no manda SMS");
        }

        List<String> envios() {
            return List.copyOf(envios);
        }

        void limpiar() {
            envios.clear();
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

        void limpiar() {
            publicaciones = 0;
        }
    }
}
