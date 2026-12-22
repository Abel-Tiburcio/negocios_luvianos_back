package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import mx.rutaluvianos.identidad.AplicacionIdentidad;
import mx.rutaluvianos.identidad.adapter.out.limitedetasa.LimitadorDeTasaEnMemoria;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorDeInvitaciones;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.valor.Correo;

/**
 * Límite de tasa por HTTP (docs/85 §5: R1 a R4, R7 a R13) contra el contexto completo. Los topes de esta clase
 * son chicos a propósito (5 por IP, 3 invitaciones, 3 restablecimientos, 20 llaves) y salen de la
 * configuración, igual que los de producción: así también se prueba que no están fijos en el código (R13).
 * El reloj se mueve a mano ({@link RelojAjustable}), sin dormir. R5 y R6 con proxy confiable están en
 * {@link LimiteDeTasaConProxyApiTest}.
 */
@SpringBootTest(classes = AplicacionIdentidad.class, properties = {
        "rutaluvianos.limite-de-tasa.por-ip.maximo=5",
        "rutaluvianos.limite-de-tasa.por-ip.ventana=PT1M",
        "rutaluvianos.limite-de-tasa.invitaciones.maximo=3",
        "rutaluvianos.limite-de-tasa.invitaciones.ventana=PT1H",
        "rutaluvianos.limite-de-tasa.restablecimientos.maximo=3",
        "rutaluvianos.limite-de-tasa.restablecimientos.ventana=PT1H",
        "rutaluvianos.limite-de-tasa.max-llaves=20",
        "rutaluvianos.limite-de-tasa.proxy-confiable=false"})
@AutoConfigureMockMvc
@Import(LimiteDeTasaApiTest.ConfiguracionDePrueba.class)
@Testcontainers(disabledWithoutDocker = true)
class LimiteDeTasaApiTest {

    private static final String CONTRASENA = "una frase muy larga 2026";
    private static final UUID X = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID Y = UUID.fromString("22222222-2222-2222-2222-222222222222");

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
        registro.add("rutaluvianos.jwt.clave-privada", ClavesDeJwtDePrueba::pem);
    }

    /** Un reloj que sigue al real y se puede adelantar a mano. */
    static final class RelojAjustable implements Reloj {

        private volatile Duration adelanto = Duration.ZERO;

        @Override
        public Instant ahora() {
            return Instant.now().plus(adelanto);
        }

        void avanzar(Duration cuanto) {
            adelanto = adelanto.plus(cuanto);
        }
    }

    @TestConfiguration
    static class ConfiguracionDePrueba {

        @Bean
        @Primary
        RelojAjustable relojAjustable() {
            return new RelojAjustable();
        }

        @Bean
        @Primary
        EnviadorDeInvitaciones enviadorDeInvitaciones() {
            return (Correo destino, String token, Rol rol, UUID negocioId, Instant venceEn) -> { };
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private RelojAjustable reloj;
    @Autowired
    private LimitadorDeTasaEnMemoria limitador;

    private int telefonos;
    private int ipsUsadas;
    private int contadorDeLogins;

    @BeforeEach
    void alinear() {
        // Cada prueba arranca con una ventana nueva: se adelanta el reloj para que las anteriores ya hayan pasado.
        reloj.avanzar(Duration.ofHours(3));
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.invitacion");
        jdbc.update("TRUNCATE identidad.intento_login");
        telefonos = 0;
        ipsUsadas = 0;
    }

    @Test
    @DisplayName("R1: una IP bajo el tope: todas las peticiones llegan al controlador (401 por credenciales, no 429)")
    void r1_bajoElTope() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("nadie@correo.com", "ip-r1").andExpect(status().isUnauthorized());
        }
    }

    @Test
    @DisplayName("R2 [abuso]: la que pasa el tope da 429 con Retry-After y DEMASIADAS_PETICIONES, y no llega al controlador")
    void r2_pasarseDelTope() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("nadie@correo.com", "ip-r2").andExpect(status().isUnauthorized());
        }
        int intentosAntes = jdbc.queryForObject("SELECT count(*) FROM identidad.intento_login", Integer.class);

        MvcResult r = login("nadie@correo.com", "ip-r2").andExpect(status().isTooManyRequests()).andReturn();

        assertAll(
                () -> assertEquals("DEMASIADAS_PETICIONES", json.readTree(r.getResponse().getContentAsByteArray())
                        .get("codigo").asText()),
                () -> assertTrue(Long.parseLong(r.getResponse().getHeader(HttpHeaders.RETRY_AFTER)) >= 1),
                () -> assertTrue(Long.parseLong(r.getResponse().getHeader(HttpHeaders.RETRY_AFTER)) <= 60),
                () -> assertTrue(r.getResponse().getContentType().startsWith("application/problem+json")),
                () -> assertEquals(intentosAntes, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.intento_login", Integer.class), "el controlador no corrió"));
    }

    @Test
    @DisplayName("R2 [abuso]: el tope vale para CADA ruta pública listada, también con barra final, y cuenta todas juntas por IP")
    void r2_todasLasRutasPublicas() throws Exception {
        for (String ruta : List.of("/v1/usuarios", "/v1/codigos", "/v1/sesiones", "/v1/sesiones/refrescar",
                "/v1/usuarios/correo/verificacion", "/v1/usuarios/telefono/verificacion",
                "/v1/contrasena/restablecimiento", "/v1/invitaciones/aceptar")) {
            String ip = "198.51.100." + (++ipsUsadas);
            for (int i = 0; i < 5; i++) {
                assertNotEquals(429, publica(ruta, ip).andReturn().getResponse().getStatus(), ruta + " #" + i);
            }
            publica(ruta, ip).andExpect(status().isTooManyRequests());
            publica(ruta + "/", ip).andExpect(status().isTooManyRequests());
        }
        // Una sola IP repartiendo peticiones en rutas distintas se pasa igual: el cupo es por IP.
        String ip = "203.0.113.50";
        for (String ruta : List.of("/v1/usuarios", "/v1/codigos", "/v1/sesiones", "/v1/sesiones/refrescar",
                "/v1/contrasena/restablecimiento")) {
            publica(ruta, ip);
        }
        publica("/v1/invitaciones/aceptar", ip).andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("R3 [abuso]: pasada la ventana la misma IP vuelve a poder")
    void r3_vuelveAPoder() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("nadie@correo.com", "ip-r3").andExpect(status().isUnauthorized());
        }
        login("nadie@correo.com", "ip-r3").andExpect(status().isTooManyRequests());

        reloj.avanzar(Duration.ofSeconds(61));

        login("nadie@correo.com", "ip-r3").andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("R4: una IP que se pasa no afecta a otra")
    void r4_otraIpNoSeAfecta() throws Exception {
        for (int i = 0; i < 6; i++) {
            login("nadie@correo.com", "ip-r4a");
        }
        login("nadie@correo.com", "ip-r4a").andExpect(status().isTooManyRequests());

        login("nadie@correo.com", "ip-r4b").andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("R5 [abuso]: con proxy NO confiable, cambiar X-Forwarded-For y CF-Connecting-IP en cada petición no evita el tope")
    void r5_cabecerasFalsasNoEvitan() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(conIp(post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                    .header("X-Forwarded-For", "9.9.9." + i).header("CF-Connecting-IP", "8.8.8." + i)
                    .content(cuerpoLogin("nadie@correo.com")), "ip-r5")).andExpect(status().isUnauthorized());
        }

        mvc.perform(conIp(post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                .header("X-Forwarded-For", "7.7.7.7").header("CF-Connecting-IP", "6.6.6.6")
                .content(cuerpoLogin("nadie@correo.com")), "ip-r5")).andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("R7 [abuso]: quien invita pasa el tope (3 aquí; 20 por defecto): la siguiente da 429 y las anteriores se atendieron")
    void r7_invitaciones() throws Exception {
        sembrar("dueno@negocio.com", "dueno");
        String token = acceso("dueno@negocio.com");
        for (int i = 0; i < 3; i++) {
            invitar(token, "ana%d@correo.com".formatted(i), "ip-r7-" + i).andExpect(status().isCreated());
        }
        int auditoriaAntes = auditorias();

        MvcResult r = invitar(token, "ana9@correo.com", "ip-r7-9").andExpect(status().isTooManyRequests())
                .andReturn();

        assertAll(
                () -> assertTrue(Long.parseLong(r.getResponse().getHeader(HttpHeaders.RETRY_AFTER)) >= 1),
                () -> assertEquals("DEMASIADAS_PETICIONES", json.readTree(r.getResponse().getContentAsByteArray())
                        .get("codigo").asText()),
                () -> assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM identidad.invitacion", Integer.class)),
                () -> assertEquals(auditoriaAntes, auditorias(), "R12: el 429 no deja auditoría"));
        // Otra persona que invita tiene su propio cupo.
        sembrar("otro@negocio.com", "dueno", Y);
        invitar(acceso("otro@negocio.com"), "bea@correo.com", "ip-r7-otro", Y).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("R8 [abuso]: restablecer más veces que el tope con el mismo correo da 429, IGUAL exista o no la cuenta, y con el mismo cuerpo")
    void r8_restablecimientosPorCorreo() throws Exception {
        sembrar("existe@correo.com", null);
        for (int i = 0; i < 3; i++) {
            restablecer("existe@correo.com", "ip-r8-a" + i).andExpect(status().isBadRequest());
            restablecer("fantasma@correo.com", "ip-r8-b" + i).andExpect(status().isBadRequest());
        }
        int auditoriaAntes = auditorias();

        MvcResult conCuenta = restablecer("existe@correo.com", "ip-r8-a9").andExpect(status().isTooManyRequests()).andReturn();
        MvcResult sinCuenta = restablecer("fantasma@correo.com", "ip-r8-b9").andExpect(status().isTooManyRequests()).andReturn();
        // Mayúsculas y espacios no evaden el tope del correo.
        restablecer("  EXISTE@Correo.com ", "ip-r8-a8").andExpect(status().isTooManyRequests());

        assertAll(
                () -> assertEquals(sinTraza(conCuenta), sinTraza(sinCuenta)),
                () -> assertTrue(Long.parseLong(conCuenta.getResponse().getHeader(HttpHeaders.RETRY_AFTER)) >= 1),
                () -> assertEquals(auditoriaAntes, auditorias(), "R12: ni el 429 por correo deja auditoría"));
    }

    @Test
    @DisplayName("R9 [abuso]: miles de IP distintas no hacen crecer la memoria del límite más allá del tope configurado")
    void r9_memoriaAcotada() throws Exception {
        for (int i = 0; i < 300; i++) {
            mvc.perform(conIp(post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                    .content(cuerpoLogin("nadie@correo.com")), "10.1.%d.%d".formatted(i / 250, i % 250)));
        }

        assertTrue(limitador.llavesRecordadas() <= 20, "llaves: " + limitador.llavesRecordadas());
    }

    @Test
    @DisplayName("R10: el 429 no revela la IP, el tope, la ventana ni cuál límite fue; es el mismo texto en todos los 429")
    void r10_cuerpoGenerico() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("nadie@correo.com", "10.9.8.7");
        }
        MvcResult delFiltro = login("nadie@correo.com", "10.9.8.7").andExpect(status().isTooManyRequests()).andReturn();
        for (int i = 0; i < 3; i++) {
            restablecer("r10@correo.com", "10.9.8." + i);
        }
        MvcResult delCorreo = restablecer("r10@correo.com", "10.9.8.100").andExpect(status().isTooManyRequests())
                .andReturn();

        String cuerpo = delFiltro.getResponse().getContentAsString();
        assertAll(
                () -> assertFalse(cuerpo.contains("10.9.8.7")),
                () -> assertFalse(cuerpo.matches("(?s).*\\b(5|60|30|3)\\b.*"), "sin números del tope: " + cuerpo),
                () -> assertFalse(cuerpo.toLowerCase().contains("ip")),
                () -> assertEquals(sinTraza(delFiltro), sinTraza(delCorreo), "el mismo 429 sin importar cuál límite"));
    }

    @Test
    @DisplayName("R11: salud y JWKS no se limitan nunca, ni pasando muchas veces el tope")
    void r11_saludYJwksLibres() throws Exception {
        for (int i = 0; i < 60; i++) {
            mvc.perform(conIp(get("/actuador/salud"), "ip-r11")).andExpect(status().isOk());
            mvc.perform(conIp(get("/.well-known/jwks.json"), "ip-r11")).andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("R12 [abuso]: inundar de 429 no deja una sola fila nueva en la auditoría")
    void r12_sinAuditoria() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("nadie@correo.com", "ip-r12");
        }
        int antes = auditorias();

        for (int i = 0; i < 100; i++) {
            login("nadie@correo.com", "ip-r12").andExpect(status().isTooManyRequests());
        }

        assertEquals(antes, auditorias());
    }

    @Test
    @DisplayName("R13: los topes salen de la configuración: aquí el tope es 5, no el 30 de producción")
    void r13_salenDeLaConfiguracion() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("nadie@correo.com", "ip-r13").andExpect(status().isUnauthorized());
        }
        login("nadie@correo.com", "ip-r13").andExpect(status().isTooManyRequests());
    }

    // ------------------------------------------------------------------
    // Ayudas
    // ------------------------------------------------------------------

    private ResultActions login(String correo, String ip) throws Exception {
        return mvc.perform(conIp(post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoLogin(correo)), ip));
    }

    /** El correo se vuelve único por petición: el bloqueo por intentos de la cuenta no se mezcla con el límite de tasa. */
    private String cuerpoLogin(String correo) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", "u" + (++contadorDeLogins) + "-" + correo);
        campos.put("contrasena", "no-es-esta-contrasena");
        campos.put("recordarme", false);
        campos.put("dispositivo", "Pruebas");
        return json.writeValueAsString(campos);
    }

    private ResultActions publica(String ruta, String ip) throws Exception {
        return mvc.perform(conIp(post(ruta).contentType(MediaType.APPLICATION_JSON).content("{}"), ip));
    }

    private ResultActions restablecer(String correo, String ip) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", correo);
        campos.put("codigo", "000000");
        campos.put("nuevaContrasena", "otra frase distinta y larga 2027");
        return mvc.perform(conIp(post("/v1/contrasena/restablecimiento").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)), ip));
    }

    private ResultActions invitar(String token, String correo, String ip) throws Exception {
        return invitar(token, correo, ip, X);
    }

    private ResultActions invitar(String token, String correo, String ip, UUID negocio) throws Exception {
        return mvc.perform(conIp(post("/v1/negocios/{id}/invitaciones", negocio)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .content(json.writeValueAsString(Map.of("correo", correo, "rol", "empleado"))), ip));
    }

    /** Cada petición dice desde qué IP llega (como la de la conexión); un texto cualquiera se vuelve una IP estable. */
    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder conIp(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder constructor, String ip) {
        return constructor.with(remota(ip));
    }

    private static RequestPostProcessor remota(String ipOEtiqueta) {
        String ip = ipOEtiqueta.matches("\\d+\\.\\d+\\.\\d+\\.\\d+") ? ipOEtiqueta : etiquetaAIp(ipOEtiqueta);
        return peticion -> {
            peticion.setRemoteAddr(ip);
            return peticion;
        };
    }

    private static String etiquetaAIp(String etiqueta) {
        int h = Math.abs(etiqueta.hashCode());
        return "172.%d.%d.%d".formatted(16 + (h % 16), (h / 16) % 256, (h / 4096) % 256);
    }

    private UUID sembrar(String correo, String rol) throws Exception {
        return sembrar(correo, rol, X);
    }

    private UUID sembrar(String correo, String rol, UUID negocio) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", "Ana");
        campos.put("apellidos", "Prueba");
        campos.put("correo", correo);
        campos.put("telefono", "60000%05d".formatted(++telefonos + Math.abs(correo.hashCode() % 90_000)));
        campos.put("contrasena", CONTRASENA);
        campos.put("aceptaMarketing", false);
        mvc.perform(conIp(post("/v1/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)), "ip-siembra-" + (++ipsUsadas))).andExpect(status().isCreated());
        jdbc.update("""
                UPDATE identidad.usuario SET estado = 'ACTIVO', correo_verificado_en = now(), telefono_verificado_en = now()
                WHERE correo = CAST(? AS citext)""", correo);
        UUID id = jdbc.queryForObject("SELECT id FROM identidad.usuario WHERE correo = CAST(? AS citext)", UUID.class,
                correo);
        if (rol != null) {
            jdbc.update("""
                    INSERT INTO identidad.usuario_rol (id, usuario_id, negocio_id, rol, estado, desde, creado_en, actualizado_en)
                    VALUES (?, ?, ?, ?, 'ACTIVO', now() - interval '1 minute', now(), now())
                    """, UUID.randomUUID(), id, negocio, rol);
        }
        return id;
    }

    /** Entra con la contraseña de siembra y devuelve el acceso (desde una IP propia, para no gastar otra). */
    private String acceso(String correo) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", correo);
        campos.put("contrasena", CONTRASENA);
        campos.put("recordarme", false);
        campos.put("dispositivo", "Pruebas");
        MvcResult r = mvc.perform(conIp(post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)), "ip-acceso-" + (++ipsUsadas))).andExpect(status().isOk())
                .andReturn();
        return json.readTree(r.getResponse().getContentAsByteArray()).get("token").asText();
    }

    private int auditorias() {
        return jdbc.queryForObject("SELECT count(*) FROM identidad.auditoria", Integer.class);
    }

    private String sinTraza(MvcResult resultado) throws Exception {
        ObjectNode nodo = (ObjectNode) json.readTree(resultado.getResponse().getContentAsByteArray());
        nodo.remove("traza");
        return resultado.getResponse().getStatus() + " " + nodo;
    }

    @SuppressWarnings("unused")
    private JsonNode leer(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsByteArray());
    }
}
