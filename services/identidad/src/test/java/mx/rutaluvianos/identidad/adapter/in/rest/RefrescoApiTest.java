package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.identidad.AplicacionIdentidad;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;

/**
 * Las pruebas obligatorias de la entrega 7b-2 (docs/71 §2.5): {@code POST /v1/sesiones/refrescar}
 * con rotación y detección de reuso, y el logout inmediato de la decisión 194.
 *
 * <p>Corre contra el contexto completo y un PostgreSQL 16 real (Testcontainers): el JWT lo firma
 * el mismo codificador de la aplicación y lo valida su mismo decodificador (con el validador de la
 * lista negra). No hay dobles: lo que se prueba es el camino de producción.</p>
 *
 * <p>Las filas se miran directamente en {@code identidad.sesion}: familia, {@code reemplazada_por},
 * {@code revocada_en}, dispositivo e IP. La rotación debe conservar los tres últimos de la fila
 * original y cambiar solo el secreto.</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class RefrescoApiTest {

    private static final String CORREO = "refresco.sesion@correo.com";
    private static final String CONTRASENA = "una frase de refresco 2026";
    private static final String TELEFONO = "7891234588";
    private static final String NOMBRE = "Carla";
    private static final String APELLIDOS = "Mendoza Ruiz";
    private static final String DISPOSITIVO = "Chrome en Android";
    private static final String ORIGEN = "http://localhost:4200";

    /** 15 minutos en segundos: la vigencia del ACCESO en producción (docs/70 §2). */
    private static final long QUINCE_MINUTOS = 900L;

    /** Los siete claims del documento, ni uno más (docs/70 §3.1). */
    private static final Set<String> CLAIMS_ESPERADOS =
            Set.of("iss", "sub", "sid", "est", "rol", "iat", "exp");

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
        registro.add("rutaluvianos.cors.origenes", () -> ORIGEN);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void baseLimpia() throws Exception {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
        registrarYActivar();
    }

    // ------------------------------------------------------------------
    // Rotación (§2.5)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("elRefrescoEntregaUnAccesoNuevo: 200, JWT válido de 15 min y el refresco nuevo")
    void elRefrescoEntregaUnAccesoNuevo() throws Exception {
        MvcResult login = iniciar();
        String refresco = campo(login, "tokenDeRefresco");

        MvcResult respuesta = refrescar(refresco)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.expiraEn").isNotEmpty())
                .andExpect(jsonPath("$.tokenDeRefresco").isNotEmpty())
                .andExpect(jsonPath("$.expiraRefresco").isNotEmpty())
                .andReturn();

        String acceso = campo(respuesta, "token");
        String[] partes = acceso.split("\\.");
        JsonNode claims = decodificar(partes[1]);
        long iat = claims.get("iat").asLong();
        long exp = claims.get("exp").asLong();

        assertAll(
                () -> assertEquals(3, partes.length, "el acceso nuevo es un JWT"),
                () -> assertTrue(acceso.startsWith("eyJ")),
                () -> assertEquals(QUINCE_MINUTOS, exp - iat,
                        "el acceso nuevo dura 15 min, como dice docs/70 §2"),
                () -> assertTrue(Instant.parse(campo(respuesta, "expiraEn"))
                        .isAfter(Instant.now().plusSeconds(QUINCE_MINUTOS - 120))),
                () -> assertNotEquals(refresco, campo(respuesta, "tokenDeRefresco"),
                        "el refresco se rota: nunca se devuelve el mismo"),
                () -> assertEquals(1, jdbc.queryForObject("""
                        SELECT count(*) FROM identidad.sesion WHERE id = CAST(? AS uuid)
                        """, Integer.class, claims.get("sid").asText()),
                        "el sid del acceso nuevo apunta a la fila nueva"),
                () -> assertEquals(200, codigoDePerfil(acceso),
                        "el acceso nuevo sirve de verdad en una ruta protegida"));
    }

    @Test
    @DisplayName("elRefrescoSeRotaEnCadaUso: el nuevo es distinto y el viejo queda reemplazada_por")
    void elRefrescoSeRotaEnCadaUso() throws Exception {
        String refrescoViejo = campo(iniciar(), "tokenDeRefresco");
        String refrescoNuevo = campo(
                refrescar(refrescoViejo).andExpect(status().isOk()).andReturn(),
                "tokenDeRefresco");

        Map<String, Object> vieja = filaPorHash(refrescoViejo);
        Map<String, Object> nueva = filaPorHash(refrescoNuevo);

        assertAll(
                () -> assertNotEquals(refrescoViejo, refrescoNuevo),
                () -> assertEquals(nueva.get("id"), vieja.get("reemplazada_por"),
                        "la fila vieja dice a qué refresco sustituyó"),
                () -> assertNotNull(vieja.get("revocada_en"),
                        "el refresco usado queda revocado"),
                () -> assertEquals(vieja.get("familia"), nueva.get("familia"),
                        "la rotación hereda la familia del login"),
                () -> assertNull(nueva.get("reemplazada_por"),
                        "el refresco nuevo todavía no se ha usado"),
                () -> assertNull(nueva.get("revocada_en")),
                () -> assertEquals(2, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion", Integer.class)));
    }

    @Test
    @DisplayName("unRefrescoYaUsadoEs401: reusar el viejo responde SESION_INVALIDA")
    void unRefrescoYaUsadoEs401() throws Exception {
        String refrescoViejo = campo(iniciar(), "tokenDeRefresco");
        refrescar(refrescoViejo).andExpect(status().isOk());

        refrescar(refrescoViejo)
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"))
                .andExpect(jsonPath("$.detail").value(SesionInvalida.MENSAJE));
    }

    @Test
    @DisplayName("elReusoRevocaLaFamilia: tras el reuso, el refresco nuevo también da 401")
    void elReusoRevocaLaFamilia() throws Exception {
        String refrescoViejo = campo(iniciar(), "tokenDeRefresco");
        String refrescoNuevo = campo(
                refrescar(refrescoViejo).andExpect(status().isOk()).andReturn(),
                "tokenDeRefresco");

        // El ladrón usa el viejo: se detecta el reuso y muere toda la cadena.
        refrescar(refrescoViejo).andExpect(status().isUnauthorized());

        refrescar(refrescoNuevo)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));

        assertAll(
                () -> assertEquals(2, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion", Integer.class)),
                () -> assertEquals(0, jdbc.queryForObject("""
                        SELECT count(*) FROM identidad.sesion
                        WHERE familia = (SELECT familia FROM identidad.sesion WHERE token_hash = ?)
                        AND revocada_en IS NULL
                        """, Integer.class, huella(refrescoViejo)),
                        "no puede quedar ningún eslabón vivo de la familia"),
                () -> assertEquals(1, jdbc.queryForObject("""
                        SELECT count(DISTINCT familia) FROM identidad.sesion
                        """, Integer.class),
                        "las dos filas son de la misma familia"));
    }

    @Test
    @DisplayName("unRefrescoVencidoEs401: con el vencimiento en el pasado")
    void unRefrescoVencidoEs401() throws Exception {
        String refresco = campo(iniciar(), "tokenDeRefresco");

        // El reloj no se puede mover en una prueba de contexto completo: se adelanta la fila.
        jdbc.update("""
                UPDATE identidad.sesion SET expira_en = now() - interval '1 hour'
                WHERE token_hash = ?
                """, huella(refresco));

        refrescar(refresco)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));
    }

    @Test
    @DisplayName("unRefrescoRevocadoPorLogoutEs401: tras DELETE /v1/sesiones/actual")
    void unRefrescoRevocadoPorLogoutEs401() throws Exception {
        MvcResult login = iniciar();
        String acceso = campo(login, "token");
        String refresco = campo(login, "tokenDeRefresco");

        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isNoContent());

        refrescar(refresco)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));
    }

    @Test
    @DisplayName("refrescarNoCambiaElDispositivoNiLaIp: la fila origen conserva los suyos y el nuevo los hereda")
    void refrescarNoCambiaElDispositivoNiLaIp() throws Exception {
        String refrescoViejo = campo(iniciar(), "tokenDeRefresco");
        Map<String, Object> antes = filaPorHashConIp(refrescoViejo);

        String refrescoNuevo = campo(
                refrescar(refrescoViejo).andExpect(status().isOk()).andReturn(),
                "tokenDeRefresco");

        Map<String, Object> vieja = filaPorHashConIp(refrescoViejo);
        Map<String, Object> nueva = filaPorHashConIp(refrescoNuevo);

        assertAll(
                () -> assertEquals(DISPOSITIVO, vieja.get("dispositivo"),
                        "la fila origen no cambia de dispositivo"),
                () -> assertEquals(antes.get("ip"), vieja.get("ip"),
                        "la fila origen no cambia de IP"),
                () -> assertEquals(DISPOSITIVO, nueva.get("dispositivo"),
                        "el refresco nuevo hereda el dispositivo"),
                () -> assertEquals(vieja.get("ip"), nueva.get("ip"),
                        "el refresco nuevo hereda la IP"),
                () -> assertNotNull(vieja.get("ip"), "el login de la prueba sí tiene IP"));
    }

    @Test
    @DisplayName("elRefrescoNoSeGuardaEnClaro: en la base solo el SHA-256 del refresco nuevo")
    void elRefrescoNoSeGuardaEnClaro() throws Exception {
        String viejo = campo(iniciar(), "tokenDeRefresco");
        String nuevo = campo(refrescar(viejo).andExpect(status().isOk()).andReturn(),
                "tokenDeRefresco");

        String guardado = jdbc.queryForObject("""
                SELECT token_hash FROM identidad.sesion WHERE token_hash = ?
                """, String.class, huella(nuevo));

        assertAll(
                () -> assertEquals(43, nuevo.length(), "32 bytes en base64url son 43 caracteres"),
                () -> assertTrue(nuevo.matches("[A-Za-z0-9_-]{43}")),
                () -> assertNotEquals(nuevo, guardado),
                () -> assertEquals(huella(nuevo), guardado, "en la base va su SHA-256"),
                () -> assertEquals(0, jdbc.queryForObject("""
                        SELECT count(*) FROM identidad.sesion WHERE token_hash = ?
                        """, Integer.class, nuevo), "el refresco en claro no está en la base"),
                () -> assertEquals(0, jdbc.queryForObject("""
                        SELECT count(*) FROM identidad.sesion WHERE token_hash = ?
                        """, Integer.class, viejo), "el refresco viejo tampoco quedó en claro"));
    }

    @Test
    @DisplayName("elAccesoNuevoNoLlevaPII: los siete claims del documento y ni correo ni teléfono")
    void elAccesoNuevoNoLlevaPII() throws Exception {
        String viejo = campo(iniciar(), "tokenDeRefresco");
        String acceso = campo(refrescar(viejo).andExpect(status().isOk()).andReturn(), "token");

        String cuerpoDelToken = new String(
                Base64.getUrlDecoder().decode(acceso.split("\\.")[1]), StandardCharsets.UTF_8);
        JsonNode claims = decodificar(acceso.split("\\.")[1]);
        List<String> nombresDeClaims = new ArrayList<>();
        claims.fieldNames().forEachRemaining(nombresDeClaims::add);

        assertAll(
                () -> assertEquals(CLAIMS_ESPERADOS, Set.copyOf(nombresDeClaims)),
                () -> assertTrue(!cuerpoDelToken.contains(CORREO), "el correo no viaja"),
                () -> assertTrue(!cuerpoDelToken.contains(TELEFONO), "el teléfono no viaja"),
                () -> assertTrue(!cuerpoDelToken.contains(NOMBRE), "el nombre no viaja"),
                () -> assertTrue(!cuerpoDelToken.contains(APELLIDOS), "los apellidos no viajan"),
                () -> assertTrue(!cuerpoDelToken.toLowerCase().contains("correo")),
                () -> assertTrue(!cuerpoDelToken.toLowerCase().contains("telefono")),
                () -> assertTrue(!cuerpoDelToken.toLowerCase().contains("nombre")));
    }

    // ------------------------------------------------------------------
    // Errores del contrato (§2.2)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("unCuerpoVacioEs400: sin tokenDeRefresco o con JSON roto es PETICION_INVALIDA")
    void unCuerpoVacioEs400() throws Exception {
        mvc.perform(post("/v1/sesiones/refrescar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PETICION_INVALIDA"));

        mvc.perform(post("/v1/sesiones/refrescar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{esto no es json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PETICION_INVALIDA"));
    }

    @Test
    @DisplayName("una cuenta bloqueada es 403 y una de baja 401, también al refrescar")
    void estadosDeCuentaNoRenuevan() throws Exception {
        String bloqueada = campo(iniciar(), "tokenDeRefresco");
        jdbc.update("""
                UPDATE identidad.usuario
                SET estado = 'BLOQUEADO', bloqueado_en = now(), bloqueo_motivo = 'Fraude'
                WHERE correo = CAST(? AS citext)
                """, CORREO);

        refrescar(bloqueada)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("CUENTA_BLOQUEADA"));

        jdbc.update("""
                UPDATE identidad.usuario
                SET estado = 'BAJA', baja_en = now(), baja_motivo = 'Ya no quiero',
                    bloqueado_en = NULL, bloqueo_motivo = NULL
                WHERE correo = CAST(? AS citext)
                """, CORREO);

        refrescar(bloqueada)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));
    }

    // ------------------------------------------------------------------
    // Decisión 194: logout inmediato
    // ------------------------------------------------------------------

    @Test
    @DisplayName("cerrarSesionMataElAccesoEnElActo: el mismo JWT da 401 en el segundo del cierre")
    void cerrarSesionMataElAccesoEnElActo() throws Exception {
        MvcResult login = iniciar();
        String acceso = campo(login, "token");
        String refresco = campo(login, "tokenDeRefresco");

        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isOk());

        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isNoContent());

        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));

        refrescar(refresco).andExpect(status().isUnauthorized());

        assertAll(
                () -> assertEquals(1, jdbc.queryForObject("""
                        SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NOT NULL
                        """, Integer.class), "el refresco quedó revocado en la base"),
                () -> assertEquals(0, jdbc.queryForObject("""
                        SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NULL
                        """, Integer.class)));
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    @Test
    @DisplayName("el reuso en una familia no toca las demás familias (H3)")
    void elReusoEnUnaFamiliaNoTocaLaOtra() throws Exception {
        // Dos sesiones del MISMO usuario = dos familias distintas.
        Map<String, Object> primera = iniciarCompleto();
        Map<String, Object> segunda = iniciarCompleto();
        String r1 = (String) primera.get("tokenDeRefresco");
        String r2 = (String) segunda.get("tokenDeRefresco");

        // Se rota la primera y se reusa el viejo: muere la familia 1.
        mvc.perform(post("/v1/sesiones/refrescar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tokenDeRefresco\":\"" + r1 + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/v1/sesiones/refrescar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tokenDeRefresco\":\"" + r1 + "\"}"))
                .andExpect(status().isUnauthorized());

        // La familia 2 tiene que seguir viva y poder refrescar.
        mvc.perform(post("/v1/sesiones/refrescar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tokenDeRefresco\":\"" + r2 + "\"}"))
                .andExpect(status().isOk());

        Integer vivas = jdbc.queryForObject(
                "SELECT count(*) FROM identidad.sesion WHERE revocada_en IS NULL", Integer.class);
        assertEquals(1, vivas, "solo debe quedar viva la familia 2");
    }

    private Map<String, Object> iniciarCompleto() throws Exception {
        return json.readValue(iniciar().getResponse().getContentAsString(), Map.class);
    }

    private MvcResult iniciar() throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", CORREO);
        campos.put("contrasena", CONTRASENA);
        campos.put("recordarme", false);
        campos.put("dispositivo", DISPOSITIVO);
        return mvc.perform(post("/v1/sesiones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(campos)))
                .andExpect(status().isOk())
                .andReturn();
    }

    private ResultActions refrescar(String tokenDeRefresco) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("tokenDeRefresco", tokenDeRefresco);
        return mvc.perform(post("/v1/sesiones/refrescar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)));
    }

    private int codigoDePerfil(String acceso) throws Exception {
        return mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andReturn().getResponse().getStatus();
    }

    private Map<String, Object> filaPorHash(String refresco) {
        return jdbc.queryForMap("""
                SELECT id, familia, reemplazada_por, revocada_en, dispositivo
                FROM identidad.sesion WHERE token_hash = ?
                """, huella(refresco));
    }

    private Map<String, Object> filaPorHashConIp(String refresco) {
        return jdbc.queryForMap("""
                SELECT dispositivo, host(ip) AS ip
                FROM identidad.sesion WHERE token_hash = ?
                """, huella(refresco));
    }

    private void registrarYActivar() throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", NOMBRE);
        campos.put("apellidos", APELLIDOS);
        campos.put("correo", CORREO);
        campos.put("telefono", TELEFONO);
        campos.put("contrasena", CONTRASENA);
        campos.put("aceptaMarketing", false);
        mvc.perform(post("/v1/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(campos)))
                .andExpect(status().isCreated());
        jdbc.update("""
                UPDATE identidad.usuario
                SET estado = 'ACTIVO', correo_verificado_en = now(), telefono_verificado_en = now()
                WHERE correo = CAST(? AS citext)
                """, CORREO);
    }

    private String campo(MvcResult respuesta, String nombre) throws Exception {
        return json.readTree(respuesta.getResponse().getContentAsByteArray())
                .get(nombre).asText();
    }

    private JsonNode decodificar(String tramoBase64Url) throws Exception {
        byte[] crudo = Base64.getUrlDecoder().decode(tramoBase64Url);
        return json.readTree(new String(crudo, StandardCharsets.UTF_8));
    }

    /** SHA-256 calculado aparte, para comprobar la huella sin llamar al código de producción. */
    private static String huella(String valor) {
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256")
                    .digest(valor.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen);
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException(imposible);
        }
    }
}
