package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.identidad.AplicacionIdentidad;

/**
 * H-01: detrás de Cloudflare ({@code IDENTIDAD_PROXY_CONFIABLE=true}) TODOS los controladores usan la IP del
 * visitante ({@code CF-Connecting-IP}), no la del túnel: el bloqueo del login es por correo + IP real y la
 * auditoría y los intentos guardan la IP real. Todas las peticiones llegan desde la IP del túnel (10.0.0.2).
 */
@SpringBootTest(classes = AplicacionIdentidad.class, properties = "rutaluvianos.limite-de-tasa.proxy-confiable=true")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class IpRealApiTest {

    private static final String TUNEL = "10.0.0.2";
    private static final String CONTRASENA = "una frase muy larga 2026";
    private static final String NUEVA = "otra frase distinta y larga 2027";
    private static final String CORREO = "dueno@negocio.com";
    private static final UUID X = UUID.fromString("11111111-1111-1111-1111-111111111111");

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

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;

    private UUID dueno;

    @BeforeEach
    void preparar() throws Exception {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", "Ana");
        campos.put("apellidos", "Prueba");
        campos.put("correo", CORREO);
        campos.put("telefono", "6000012345");
        campos.put("contrasena", CONTRASENA);
        campos.put("aceptaMarketing", false);
        desde("198.51.100.200", post("/v1/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos))).andExpect(status().isCreated());
        jdbc.update("""
                UPDATE identidad.usuario SET estado = 'ACTIVO', correo_verificado_en = now(), telefono_verificado_en = now()
                WHERE correo = CAST(? AS citext)""", CORREO);
        dueno = jdbc.queryForObject("SELECT id FROM identidad.usuario", UUID.class);
        jdbc.update("""
                INSERT INTO identidad.usuario_rol (id, usuario_id, negocio_id, rol, estado, desde, creado_en, actualizado_en)
                VALUES (?, ?, ?, 'dueno', 'ACTIVO', now() - interval '1 minute', now(), now())
                """, UUID.randomUUID(), dueno, X);
    }

    @Test
    @DisplayName("H-01 [abuso]: 6 logins malos desde 6 IP de Cloudflare distintas NO bloquean al dueño legítimo desde otra IP; la IP guardada es la real, no la del túnel")
    void bloqueoPorCorreoYIpReal() throws Exception {
        for (int i = 1; i <= 6; i++) {
            login(CONTRASENA + "x", "198.51.100." + i).andExpect(status().isUnauthorized());
        }

        login(CONTRASENA, "198.51.100.77").andExpect(status().isOk());

        List<String> ips = jdbc.queryForList("SELECT DISTINCT host(ip) FROM identidad.intento_login", String.class);
        assertAll(
                () -> assertTrue(ips.contains("198.51.100.77"), ips.toString()),
                () -> assertTrue(ips.contains("198.51.100.3"), ips.toString()),
                () -> assertTrue(!ips.contains(TUNEL), "nunca la IP del túnel: " + ips));
    }

    @Test
    @DisplayName("H-01 [abuso]: restablecer cuenta los fallos por IP real: 6 intentos desde 6 IP de Cloudflare no bloquean; desde una sola IP real, sí")
    void restablecerUsaLaIpReal() throws Exception {
        for (int i = 1; i <= 6; i++) {
            restablecer("198.51.100." + i).andExpect(status().isBadRequest());
        }
        for (int i = 0; i < 5; i++) {
            restablecer("198.51.100.50").andExpect(status().isBadRequest());
        }
        restablecer("198.51.100.50").andExpect(status().isTooManyRequests());
        assertTrue(!jdbc.queryForList("SELECT DISTINCT host(ip) FROM identidad.intento_login", String.class)
                .contains(TUNEL));
    }

    private ResultActions restablecer(String ipReal) throws Exception {
        return desde(ipReal, post("/v1/contrasena/restablecimiento").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("correo", CORREO, "codigo", "999999",
                        "nuevaContrasena", NUEVA))));
    }

    @Test
    @DisplayName("H-01: desde UNA misma IP real, 5 fallos sí bloquean (el bloqueo sigue siendo por correo + IP)")
    void mismaIpRealSiBloquea() throws Exception {
        for (int i = 0; i < 5; i++) {
            login(CONTRASENA + "x", "198.51.100.9").andExpect(status().isUnauthorized());
        }

        login(CONTRASENA, "198.51.100.9").andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("H-01: la auditoría de cambiar la contraseña y de invitar guardan la IP de Cloudflare, no la del túnel")
    void auditoriaConIpReal() throws Exception {
        String token = json.readTree(login(CONTRASENA, "198.51.100.10").andReturn().getResponse()
                .getContentAsByteArray()).get("token").asText();

        desde("198.51.100.11", put("/v1/usuarios/yo/contrasena").contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .content(json.writeValueAsString(Map.of("actual", CONTRASENA, "nueva", NUEVA))))
                .andExpect(status().isNoContent());
        String token2 = json.readTree(login(NUEVA, "198.51.100.12").andReturn().getResponse()
                .getContentAsByteArray()).get("token").asText();
        desde("198.51.100.13", post("/v1/negocios/{id}/invitaciones", X).contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2)
                .content(json.writeValueAsString(Map.of("correo", "ana@correo.com", "rol", "empleado"))))
                .andExpect(status().isCreated());

        assertAll(
                () -> assertEquals("198.51.100.11", ipDeAuditoria("CAMBIAR_CONTRASENA")),
                () -> assertEquals("198.51.100.13", ipDeAuditoria("INVITAR_PERSONA")));
    }

    @Test
    @DisplayName("H-01: el segundo paso audita con la IP de Cloudflare (configurar la app y verificar un código malo), nunca con la del túnel")
    void segundoPasoConIpReal() throws Exception {
        jdbc.update("""
                INSERT INTO identidad.usuario_rol (id, usuario_id, negocio_id, rol, estado, desde, creado_en, actualizado_en)
                VALUES (?, ?, NULL, 'admin', 'ACTIVO', now() - interval '1 minute', now(), now())
                """, UUID.randomUUID(), dueno);
        String intermedio = json.readTree(login(CONTRASENA, "198.51.100.20").andReturn().getResponse()
                .getContentAsByteArray()).get("tokenIntermedio").asText();

        desde("198.51.100.21", post("/v1/sesiones/segundo-paso/app")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio)).andExpect(status().isOk());
        desde("198.51.100.22", post("/v1/sesiones/segundo-paso/verificacion").contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + intermedio)
                .content("{\"codigo\":\"000000\"}")).andExpect(status().is4xxClientError());

        List<String> ips = jdbc.queryForList(
                "SELECT DISTINCT host(ip) FROM identidad.auditoria WHERE usuario_id = ? AND ip IS NOT NULL",
                String.class, dueno);
        assertAll(
                () -> assertTrue(ips.contains("198.51.100.21"), ips.toString()),
                () -> assertTrue(ips.contains("198.51.100.22"), ips.toString()),
                () -> assertTrue(!ips.contains(TUNEL), ips.toString()));
    }

    private String ipDeAuditoria(String accion) {
        return jdbc.queryForObject(
                "SELECT host(ip) FROM identidad.auditoria WHERE accion = ? AND usuario_id = ? AND resultado = 'ok'",
                String.class, accion, dueno);
    }

    private ResultActions login(String contrasena, String ipReal) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", CORREO);
        campos.put("contrasena", contrasena);
        campos.put("recordarme", false);
        campos.put("dispositivo", "Pruebas");
        return desde(ipReal, post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)));
    }

    private ResultActions desde(String ipReal,
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder constructor) throws Exception {
        return mvc.perform(constructor.header("CF-Connecting-IP", ipReal).with(p -> {
            p.setRemoteAddr(TUNEL);
            return p;
        }));
    }
}
