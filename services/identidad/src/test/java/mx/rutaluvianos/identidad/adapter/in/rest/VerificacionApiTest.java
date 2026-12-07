package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.identidad.AplicacionIdentidad;
import mx.rutaluvianos.identidad.application.dto.CanalEnvio;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;

/**
 * Contrato de los endpoints de verificación (entrega 6c, docs/59 §3.3 y §3.4, §6).
 *
 * <p>No usa una base falsa: arranca el contexto completo y Flyway contra un PostgreSQL 16 real
 * (Testcontainers). El código de 6 dígitos no se lee de un registro —es un secreto y el enviador
 * de desarrollo no lo imprime (docs/50 §14, docs/60)— sino del <strong>doble</strong> de
 * {@link EnviadorCodigo} que esta configuración sustituye por el adaptador real. El flujo que se
 * prueba es el de verdad: registrar, pedir código, verificar por HTTP y comprobar la fila en la
 * base.</p>
 *
 * <p>Si Docker no responde, la clase se salta y el script la reporta como NO verificada; nunca se
 * finge que pasó (docs/56 §8).</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@Import(VerificacionApiTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class VerificacionApiTest {

    private static final String CORREO = "ana.verifica@correo.com";
    private static final String TELEFONO = "+527891234567";
    private static final String CONTRASENA = "una frase muy larga 2026";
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
        registro.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registro.add("spring.jpa.open-in-view", () -> "false");
        registro.add("rutaluvianos.jwt.secreto", () -> SecretoDeJwtDePrueba.VALOR);
    }

    /** Sustituye al enviador de desarrollo por uno que guarda el código para la prueba. */
    @TestConfiguration
    static class ConfiguracionDePrueba {

        @Bean
        @Primary
        EnviadorQueCaptura enviadorQueCaptura() {
            return new EnviadorQueCaptura();
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EnviadorQueCaptura enviador;

    @BeforeEach
    void baseLimpia() {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
        enviador.limpiar();
    }

    // ------------------------------------------------------------------
    // El flujo completo: registro -> correo -> teléfono -> ACTIVO
    // ------------------------------------------------------------------

    @Test
    @DisplayName("flujo completo: verificar correo deja PENDIENTE y confirmar teléfono activa la cuenta")
    void elFlujoCompletoActivaLaCuenta() throws Exception {
        registrar();

        verificarCorreo(CORREO, enviador.ultimoCodigo(CanalEnvio.CORREO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"));

        mvc.perform(post("/v1/codigos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codigo(TELEFONO, "VERIFICAR_TELEFONO")))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.canal").value("SMS"));

        verificarTelefono(TELEFONO, enviador.ultimoCodigo(CanalEnvio.SMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACTIVO"));

        assertAll(
                () -> assertEquals("ACTIVO", estadoEnLaBase()),
                () -> assertNotNull(fecha("correo_verificado_en"),
                        "falta la fecha de verificación del correo"),
                () -> assertNotNull(fecha("telefono_verificado_en"),
                        "falta la fecha de confirmación del teléfono"));
    }

    // ------------------------------------------------------------------
    // Errores del código: mismo 400 y mismo texto, sin revelar la cuenta
    // ------------------------------------------------------------------

    @Test
    @DisplayName("código equivocado: 400 CODIGO_INVALIDO idéntico a un correo sin cuenta")
    void codigoEquivocadoNoRevelaSiExisteLaCuenta() throws Exception {
        registrar();

        String conCuenta = verificarCorreo(CORREO, CODIGO_MALO)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CODIGO_INVALIDO"))
                .andExpect(jsonPath("$.detail").value(CodigoInvalido.MENSAJE))
                .andExpect(content().string(not(containsString(CORREO))))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        String sinCuenta = verificarCorreo("nadie@correo.com", CODIGO_MALO)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CODIGO_INVALIDO"))
                .andExpect(jsonPath("$.detail").value(CodigoInvalido.MENSAJE))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertFalse(sinCuenta.contains("nadie@correo.com"),
                "la respuesta no puede repetir el correo consultado");
        assertEquals(1, intentosDelCodigo(),
                "solo el intento de la cuenta real suma; el correo inexistente no crea nada");
    }

    @Test
    @DisplayName("código vencido: 400 CODIGO_INVALIDO con el mismo mensaje")
    void codigoVencidoEs400() throws Exception {
        registrar();
        String codigo = enviador.ultimoCodigo(CanalEnvio.CORREO);
        jdbc.update("""
                UPDATE identidad.codigo_acceso
                SET expira_en = now() - interval '1 hour'
                WHERE tipo = 'VERIFICAR_CORREO'
                """);

        verificarCorreo(CORREO, codigo)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CODIGO_INVALIDO"))
                .andExpect(jsonPath("$.detail").value(CodigoInvalido.MENSAJE));
    }

    @Test
    @DisplayName("código agotado: cinco fallos y ni el código correcto vuelve a servir")
    void cincoFallosAgotanElCodigo() throws Exception {
        registrar();
        String codigo = enviador.ultimoCodigo(CanalEnvio.CORREO);

        for (int intento = 1; intento <= 5; intento++) {
            verificarCorreo(CORREO, CODIGO_MALO)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("CODIGO_INVALIDO"))
                    .andExpect(jsonPath("$.detail").value(CodigoInvalido.MENSAJE));
        }
        assertEquals(5, intentosDelCodigo(), "los intentos no se guardaron: la fuerza bruta no se agota");

        verificarCorreo(CORREO, codigo)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CODIGO_INVALIDO"))
                .andExpect(jsonPath("$.detail").value(CodigoInvalido.MENSAJE));
        assertNull(fecha("correo_verificado_en"));
    }

    @Test
    @DisplayName("verificar dos veces con el mismo código: 400, el código ya está usado")
    void elMismoCodigoNoSirveDosVeces() throws Exception {
        registrar();
        String codigo = enviador.ultimoCodigo(CanalEnvio.CORREO);

        verificarCorreo(CORREO, codigo).andExpect(status().isOk());

        verificarCorreo(CORREO, codigo)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CODIGO_INVALIDO"))
                .andExpect(jsonPath("$.detail").value(CodigoInvalido.MENSAJE));

        assertNotNull(fecha("correo_verificado_en"),
                "el rechazo del segundo intento no puede deshacer la verificación buena");
    }

    @Test
    @DisplayName("cuenta bloqueada: 403 CUENTA_BLOQUEADA, aunque tenga un código vigente")
    void cuentaBloqueadaEs403() throws Exception {
        registrar();
        String codigo = enviador.ultimoCodigo(CanalEnvio.CORREO);
        jdbc.update("""
                UPDATE identidad.usuario SET estado = 'BLOQUEADO',
                bloqueado_en = now(), bloqueo_motivo = 'Orden de la autoridad'
                WHERE correo = CAST(? AS citext)
                """, CORREO);

        verificarCorreo(CORREO, codigo)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("CUENTA_BLOQUEADA"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(content().string(not(containsString(CORREO))));

        assertAll(
                () -> assertNull(fecha("correo_verificado_en")),
                () -> assertNull(usadoEnDelCodigo()));
    }

    @Test
    @DisplayName("sin código vigente: 400 CODIGO_INVALIDO (no 404 ni 409)")
    void sinCodigoVigenteEs400() throws Exception {
        registrar();

        verificarTelefono(TELEFONO, CODIGO_MALO)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CODIGO_INVALIDO"))
                .andExpect(jsonPath("$.detail").value(CodigoInvalido.MENSAJE));
    }

    // ------------------------------------------------------------------
    // Lo que la respuesta NO lleva
    // ------------------------------------------------------------------

    @Test
    @DisplayName("la respuesta lleva solo el estado: ni código, ni correo, ni teléfono")
    void laRespuestaNoLlevaElCodigoNiDatosPersonales() throws Exception {
        registrar();
        String codigo = enviador.ultimoCodigo(CanalEnvio.CORREO);

        MvcResult respuesta = verificarCorreo(CORREO, codigo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andReturn();
        String cuerpo = respuesta.getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertAll(
                () -> assertEquals("{\"estado\":\"PENDIENTE\"}", cuerpo.trim(),
                        "la respuesta debe tener solo el estado"),
                () -> assertFalse(cuerpo.contains(codigo), "el código no sale en la respuesta"),
                () -> assertFalse(cuerpo.contains(CORREO), "el correo no sale en la respuesta"),
                () -> assertFalse(cuerpo.contains(TELEFONO), "el teléfono no sale en la respuesta"),
                () -> assertFalse(cuerpo.contains("López"), "el nombre no sale en la respuesta"));
    }

    // ------------------------------------------------------------------
    // Borde: formato del código
    // ------------------------------------------------------------------

    @Test
    @DisplayName("código de cinco dígitos: 400 PETICION_INVALIDA antes de tocar la base")
    void codigoConFormatoInvalidoEs400() throws Exception {
        registrar();

        mvc.perform(post("/v1/usuarios/correo/verificacion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoVerificacion("correo", CORREO, "12345")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PETICION_INVALIDA"))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")));
    }

    // ------------------------------------------------------------------
    // Peticiones y datos de prueba
    // ------------------------------------------------------------------

    private void registrar() throws Exception {
        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro()))
                .andExpect(status().isCreated());
    }

    private ResultActions verificarCorreo(
            String correo, String codigo) throws Exception {
        return mvc.perform(post("/v1/usuarios/correo/verificacion")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoVerificacion("correo", correo, codigo)));
    }

    private ResultActions verificarTelefono(
            String telefono, String codigo) throws Exception {
        return mvc.perform(post("/v1/usuarios/telefono/verificacion")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoVerificacion("telefono", telefono, codigo)));
    }

    private String registro() throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", "Ana");
        campos.put("apellidos", "López Ramírez");
        campos.put("correo", CORREO);
        campos.put("telefono", TELEFONO);
        campos.put("contrasena", CONTRASENA);
        campos.put("aceptaMarketing", false);
        return json.writeValueAsString(campos);
    }

    private String codigo(String identificador, String tipo) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("identificador", identificador);
        campos.put("tipo", tipo);
        return json.writeValueAsString(campos);
    }

    /**
     * El JSON se escribe con el nombre que documenta cada endpoint ({@code correo} o
     * {@code telefono}), no con el nombre interno del DTO.
     */
    private String cuerpoVerificacion(String campo, String valor, String codigo) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put(campo, valor);
        campos.put("codigo", codigo);
        return json.writeValueAsString(campos);
    }

    private String estadoEnLaBase() {
        return jdbc.queryForObject("SELECT estado FROM identidad.usuario", String.class);
    }

    private Timestamp fecha(String columna) {
        return jdbc.queryForObject(
                "SELECT " + columna + " FROM identidad.usuario", Timestamp.class);
    }

    private Timestamp usadoEnDelCodigo() {
        return jdbc.queryForObject(
                "SELECT usado_en FROM identidad.codigo_acceso WHERE tipo = 'VERIFICAR_CORREO'",
                Timestamp.class);
    }

    private int intentosDelCodigo() {
        Integer intentos = jdbc.queryForObject(
                "SELECT intentos FROM identidad.codigo_acceso WHERE tipo = 'VERIFICAR_CORREO'",
                Integer.class);
        return intentos == null ? 0 : intentos;
    }

    // ------------------------------------------------------------------
    // Doble que sustituye al proveedor de correo/SMS
    // ------------------------------------------------------------------

    /**
     * No envía nada: guarda el destino y el código en claro que se habría enviado, para que la
     * prueba pueda usar el código que el caso de uso generó de verdad.
     */
    static final class EnviadorQueCaptura implements EnviadorCodigo {

        private final List<Envio> envios = new CopyOnWriteArrayList<>();

        record Envio(CanalEnvio canal, String destino, String codigo) {
        }

        @Override
        public void enviarPorCorreo(Correo destino, String codigo) {
            envios.add(new Envio(CanalEnvio.CORREO, destino.valor(), codigo));
        }

        @Override
        public void enviarPorSms(Telefono destino, String codigo) {
            envios.add(new Envio(CanalEnvio.SMS, destino.valor(), codigo));
        }

        String ultimoCodigo(CanalEnvio canal) {
            return envios.stream()
                    .filter(envio -> envio.canal() == canal)
                    .reduce((primero, segundo) -> segundo)
                    .orElseThrow(() -> new AssertionError("no se envió código por " + canal))
                    .codigo();
        }

        void limpiar() {
            envios.clear();
        }
    }
}
