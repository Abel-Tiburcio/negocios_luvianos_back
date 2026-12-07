package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.application.dobles.GeneradorCodigoFijo;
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
import mx.rutaluvianos.identidad.application.caso.SolicitarCodigo;
import mx.rutaluvianos.identidad.application.dto.CodigoEnviado;
import mx.rutaluvianos.identidad.application.dto.SolicitudCodigo;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.valor.CodigoId;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Pedir un codigo es <strong>todo o nada</strong> (decision 167, docs/56 seccion 11).
 *
 * <p>El caso de uso escribe dos veces: marca usados los codigos anteriores y guarda el nuevo. Si
 * el segundo guardado falla, el rollback tiene que devolver el codigo viejo a la vida; antes cada
 * escritura abria su propia transaccion y la persona quedaba sin el codigo viejo (invalido) y sin
 * el nuevo: no podia verificar nada hasta pedir otro, y el limite de envios se lo impedia.</p>
 *
 * <p>Arranca JPA + Flyway + PostgreSQL 16 real (Testcontainers) y el {@link TransaccionSpring} de
 * verdad. Si Docker no responde, la clase se salta y el script la reporta como NO verificada.</p>
 */
@SpringBootTest(classes = SolicitudDeCodigoAtomicaTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class SolicitudDeCodigoAtomicaTest {

    private static final String CORREO = "maria@correo.com";
    private static final String TELEFONO = "7891234567";
    private static final String CONTRASENA = "contrasena-larga-2026";
    private static final LocalDate NACIMIENTO = LocalDate.of(1990, 5, 20);
    private static final Instant AHORA = Instant.parse("2026-12-05T10:00:00Z");
    private static final String CODIGO_NUEVO = "123456";
    private static final String CODIGO_VIEJO = "654321";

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
        GeneradorCodigoFijo generadorCodigo() {
            return new GeneradorCodigoFijo();
        }

        @Bean
        EnviadorFalso enviador() {
            return new EnviadorFalso();
        }
    }

    @Autowired
    private RepositorioUsuarios usuarios;

    @Autowired
    private RepositorioCodigos codigos;

    @Autowired
    private Transaccion transaccion;

    @Autowired
    private RelojFijo reloj;

    @Autowired
    private HashFalso servicioHash;

    @Autowired
    private GeneradorCodigoFijo generadorCodigo;

    @Autowired
    private EnviadorFalso enviador;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void baseLimpia() {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        enviador.limpiar();
    }

    // ------------------------------------------------------------------
    // La prueba central: falla el guardado del nuevo y el viejo sigue sirviendo
    // ------------------------------------------------------------------

    @Test
    @DisplayName("167: si falla el guardar del código nuevo, el anterior no queda invalidado")
    void siFallaElCodigoNuevoElAnteriorSigueVigente() {
        UsuarioId usuarioId = usuarioGuardado();
        sembrarCodigoViejo(usuarioId);

        SolicitarCodigo caso = solicitarCodigoCon(
                new RepositorioCodigosQueFalla(codigos));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> caso.ejecutar(new SolicitudCodigo(CORREO, TipoCodigo.VERIFICAR_CORREO)));

        Optional<CodigoAcceso> vigente = codigos.buscarVigente(usuarioId,
                TipoCodigo.VERIFICAR_CORREO);

        assertAll(
                () -> assertEquals("fallo simulado al guardar el codigo nuevo", error.getMessage(),
                        "la excepción del segundo guardado se propaga; el cliente ve el 500"),
                () -> assertTrue(vigente.isPresent(),
                        "quedó la persona sin código: el rollback no devolvió el anterior"),
                () -> assertEquals("hash:" + CODIGO_VIEJO, vigente.orElseThrow().hash(),
                        "el código vigente debe seguir siendo el viejo, no uno a medias"),
                () -> assertEquals(1, codigosGuardados(),
                        "quedó escrita la invalidación o el código nuevo de una transacción revertida"),
                () -> assertTrue(enviador.envios().isEmpty(),
                        "no se puede mandar el código de una transacción que se revirtió"));
    }

    @Test
    @DisplayName("167: pedir un código con éxito invalida el anterior y guarda el nuevo (1 y 1)")
    void elCaminoBuenoInvalidaElAnteriorYGuardaElNuevo() {
        UsuarioId usuarioId = usuarioGuardado();
        sembrarCodigoViejo(usuarioId);

        CodigoEnviado respuesta = solicitarCodigoCon(codigos)
                .ejecutar(new SolicitudCodigo(CORREO, TipoCodigo.VERIFICAR_CORREO));

        CodigoAcceso vigente = codigos.buscarVigente(usuarioId, TipoCodigo.VERIFICAR_CORREO)
                .orElseThrow();

        assertAll(
                () -> assertTrue(respuesta.enviado()),
                () -> assertEquals(2, codigosGuardados(),
                        "el viejo se marca usado, no se borra: queda el rastro del envío"),
                () -> assertEquals("hash:" + CODIGO_NUEVO, vigente.hash()),
                () -> assertEquals(List.of(CODIGO_NUEVO), enviador.envios(),
                        "el código en claro sale al enviador solo después del commit"));
    }

    // ------------------------------------------------------------------
    // Cableado
    // ------------------------------------------------------------------

    private SolicitarCodigo solicitarCodigoCon(RepositorioCodigos repositorioDeCodigos) {
        return new SolicitarCodigo(usuarios, repositorioDeCodigos, servicioHash, enviador, reloj,
                generadorCodigo, transaccion);
    }

    /** Una cuenta PENDIENTE real en la base: es la que puede pedir código. */
    private UsuarioId usuarioGuardado() {
        Usuario usuario = Usuario.registrar(UsuarioId.generar(),
                new NombrePersona("María", "López Ramírez"),
                new Correo(CORREO),
                new Telefono(TELEFONO),
                new Contrasena(CONTRASENA),
                servicioHash.hash(CONTRASENA),
                NACIMIENTO,
                false,
                AHORA);
        usuarios.guardar(usuario);
        return usuario.id();
    }

    /** Un código anterior vigente, el que la persona ya tenía en la mano. */
    private void sembrarCodigoViejo(UsuarioId usuarioId) {
        codigos.guardar(CodigoAcceso.generar(CodigoId.generar(), usuarioId,
                TipoCodigo.VERIFICAR_CORREO, "hash:" + CODIGO_VIEJO, AHORA.minusSeconds(600)));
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
     * Envuelve al repositorio real: invalidar los anteriores y guardar el nuevo pasan de verdad
     * por SQL dentro de la transacción, y después se lanza. Así el rollback tiene algo que
     * deshacer y la prueba no puede pasar porque nunca se escribió nada.
     */
    static final class RepositorioCodigosQueFalla implements RepositorioCodigos {

        private final RepositorioCodigos real;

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
            throw new IllegalStateException("fallo simulado al guardar el codigo nuevo");
        }

        @Override
        public void invalidarAnteriores(UsuarioId usuarioId, TipoCodigo tipo, Instant ahora) {
            real.invalidarAnteriores(usuarioId, tipo, ahora);
        }

        @Override
        public int contarEnviados(UsuarioId usuarioId, TipoCodigo tipo, Instant desde) {
            return real.contarEnviados(usuarioId, tipo, desde);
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

    static final class GeneradorCodigoFijo implements GeneradorCodigo {

        @Override
        public String generar() {
            return CODIGO_NUEVO;
        }
    }

    /** No manda nada; guarda el código en claro que se habría enviado, para comprobarlo. */
    static final class EnviadorFalso implements EnviadorCodigo {

        private final List<String> envios = new ArrayList<>();

        @Override
        public void enviarPorCorreo(Correo destino, String codigo) {
            envios.add(codigo);
        }

        @Override
        public void enviarPorSms(Telefono destino, String codigo) {
            throw new AssertionError("esta prueba no manda SMS");
        }

        List<String> envios() {
            return List.copyOf(envios);
        }

        void limpiar() {
            envios.clear();
        }
    }
}
