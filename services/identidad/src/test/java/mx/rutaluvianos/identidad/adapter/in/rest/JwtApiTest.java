package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.identidad.AplicacionIdentidad;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.ManejadorDeAccesoDenegado;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.PuntoDeEntradaNoAutenticado;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Las pruebas obligatorias de la entrega 7b-1 (docs/70 §8): el acceso es un JWT RS256 sin datos
 * personales, el refresco es opaco y se guarda hasheado, y los 401/403 de la cadena salen con el
 * cuerpo RFC 7807 de siempre.
 *
 * <p>Corre contra el contexto completo y un PostgreSQL 16 real (Testcontainers): el token se firma
 * con el mismo {@code JwtEncoder} de la aplicación y se valida con su mismo {@code JwtDecoder}, así
 * que lo que se prueba es el camino de producción, no un doble.</p>
 *
 * <p>Las dos pruebas de la vigencia por perfil son {@code elJwtVenceEnQuinceMinutos} (aquí) y
 * {@code conPerfilQaVenceEnDoceHoras} ({@link JwtDelPerfilQaTest}, con el perfil {@code qa}). La
 * guardia que impide arrancar {@code qa} en producción es {@link GuardiaDeEntornoTest}.</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class JwtApiTest {

    private static final String CORREO = "jwt.sesion@correo.com";
    private static final String CONTRASENA = "otra frase larga 2026";
    private static final String TELEFONO = "7891234599";
    private static final String NOMBRE = "Beto";
    private static final String APELLIDOS = "Ruiz Campos";
    private static final String DISPOSITIVO = "Chrome en Android";
    private static final String ORIGEN_PERMITIDO = "http://localhost:4200";

    /** 15 minutos en segundos: la vigencia de producción (docs/70 §2). */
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
        registro.add("rutaluvianos.jwt.clave-privada", ClavesDeJwtDePrueba::pem);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JwtEncoder codificador;

    @Autowired
    private com.nimbusds.jose.jwk.JWKSet clavesPublicas;

    @Value("${rutaluvianos.jwt.emisor}")
    private String emisor;

    @Value("${rutaluvianos.jwt.acceso-ttl}")
    private Duration vigenciaDelAcceso;

    @BeforeEach
    void baseLimpia() throws Exception {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
        registrarYActivar();
    }

    // ------------------------------------------------------------------
    // §8: el token de acceso
    // ------------------------------------------------------------------

    @Test
    @DisplayName("§8 elTokenEsUnJwt: tres partes separadas por puntos y alg=RS256 en la cabecera")
    void elTokenEsUnJwt() throws Exception {
        String acceso = entrar();

        String[] partes = acceso.split("\\.");
        JsonNode cabecera = decodificar(partes[0]);

        assertAll(
                () -> assertEquals(3, partes.length,
                        "un JWS son cabecera.cuerpo.firma"),
                () -> assertEquals("RS256", cabecera.get("alg").asText(),
                        "la firma tiene que ser RS256 (decisión 241)"),
                () -> assertEquals("JWT", cabecera.get("typ").asText()),
                () -> assertFalse(partes[0].isBlank() || partes[1].isBlank() || partes[2].isBlank()),
                () -> assertTrue(partes[2].length() >= 342,
                        "la firma RSA-2048 son 256 bytes en base64url"));
    }

    @Test
    @DisplayName("§8 elJwtNoLlevaDatosPersonales: ni correo, ni teléfono, ni nombre en el cuerpo")
    void elJwtNoLlevaDatosPersonales() throws Exception {
        String acceso = entrar();
        JsonNode claims = decodificar(acceso.split("\\.")[1]);
        String cuerpoDelToken = new String(
                Base64.getUrlDecoder().decode(acceso.split("\\.")[1]), StandardCharsets.UTF_8);

        List<String> nombresDeClaims = new ArrayList<>();
        claims.fieldNames().forEachRemaining(nombresDeClaims::add);

        assertAll(
                () -> assertEquals(CLAIMS_ESPERADOS, Set.copyOf(nombresDeClaims),
                        "los claims son exactamente los de docs/70 §3.1"),
                () -> assertFalse(cuerpoDelToken.contains(CORREO), "el correo no viaja en el token"),
                () -> assertFalse(cuerpoDelToken.contains(TELEFONO), "el teléfono no viaja"),
                () -> assertFalse(cuerpoDelToken.contains(NOMBRE), "el nombre no viaja"),
                () -> assertFalse(cuerpoDelToken.contains(APELLIDOS), "los apellidos no viajan"),
                () -> assertFalse(cuerpoDelToken.toLowerCase().contains("correo")),
                () -> assertFalse(cuerpoDelToken.toLowerCase().contains("telefono")),
                () -> assertFalse(cuerpoDelToken.toLowerCase().contains("nombre")));
    }

    @Test
    @DisplayName("§8 elJwtVenceEnQuinceMinutos: exp - iat = 900 s con el perfil por defecto")
    void elJwtVenceEnQuinceMinutos() throws Exception {
        String acceso = entrar();
        JsonNode claims = decodificar(acceso.split("\\.")[1]);

        long iat = claims.get("iat").asLong();
        long exp = claims.get("exp").asLong();

        assertAll(
                () -> assertEquals(QUINCE_MINUTOS, exp - iat,
                        "el acceso dura 15 minutos en producción (docs/70 §2)"),
                () -> assertEquals(QUINCE_MINUTOS, vigenciaDelAcceso.toSeconds(),
                        "application.yml no puede alargar el acceso por defecto"),
                () -> assertTrue(Math.abs(iat - Instant.now().getEpochSecond()) <= 60,
                        "iat tiene que ser «ahora»"));
    }

    @Test
    @DisplayName("el JWT lleva el sid de la sesión guardada, el estado y el rol vacío (docs/70 §3.1)")
    void elJwtLlevaElSidDeLaSesionGuardada() throws Exception {
        String acceso = entrar();
        JsonNode claims = decodificar(acceso.split("\\.")[1]);

        String sid = claims.get("sid").asText();
        String usuarioId = jdbc.queryForObject(
                "SELECT id::text FROM identidad.usuario WHERE correo = CAST(? AS citext)",
                String.class, CORREO);

        assertAll(
                () -> assertEquals(emisor, claims.get("iss").asText()),
                () -> assertEquals(usuarioId, claims.get("sub").asText(),
                        "sub es el usuarioId: el mismo de la fila de usuario"),
                () -> assertEquals(1, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion WHERE id = CAST(? AS uuid)",
                        Integer.class, sid), "sid apunta a la sesión que se guardó"),
                () -> assertEquals("ACTIVO", claims.get("est").asText()),
                () -> assertEquals(0, claims.get("rol").size(),
                        "el rol viaja vacío hasta la entrega 7a"));
    }

    // ------------------------------------------------------------------
    // §8: el token de refresco
    // ------------------------------------------------------------------

    @Test
    @DisplayName("§8 elRefrescoNoEsUnJwtYSeGuardaHasheado: 43 caracteres y solo el SHA-256 en la base")
    void elRefrescoNoEsUnJwtYSeGuardaHasheado() throws Exception {
        MvcResult respuesta = iniciar()
                .andExpect(status().isOk())
                .andReturn();
        String refresco = campo(respuesta, "tokenDeRefresco");
        String guardado = jdbc.queryForObject(
                "SELECT token_hash FROM identidad.sesion", String.class);

        assertAll(
                () -> assertEquals(43, refresco.length(),
                        "32 bytes en base64url sin relleno son 43 caracteres"),
                () -> assertTrue(refresco.matches("[A-Za-z0-9_-]{43}")),
                () -> assertFalse(refresco.contains("."),
                        "el refresco no es un JWT a propósito: tiene que poder revocarse"),
                () -> assertNotEquals(refresco, guardado),
                () -> assertEquals(huella(refresco), guardado, "en la base va su SHA-256"),
                () -> assertEquals(64, guardado.length()),
                () -> assertEquals(0, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion WHERE token_hash = ?",
                        Integer.class, refresco)));
    }

    // ------------------------------------------------------------------
    // §8: los 401 y el preflight
    // ------------------------------------------------------------------

    @Test
    @DisplayName("§8 unJwtVencidoEs401ConElCuerpoDeSiempre: RFC 7807 con SESION_INVALIDA y traza")
    void unJwtVencidoEs401ConElCuerpoDeSiempre() throws Exception {
        MvcResult respuesta = mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtVencido()))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.type").value("https://rutaluvianos.com/errores/sesion-invalida"))
                .andExpect(jsonPath("$.traza").exists())
                .andReturn();

        String trazaCabecera = respuesta.getResponse().getHeader(FiltroDeTraza.CABECERA);
        String trazaCuerpo = campo(respuesta, "traza");

        assertAll(
                () -> assertNotNull(trazaCabecera,
                        "el 401 de la cadena también lleva X-Traza (docs/70 §4)"),
                () -> assertEquals(trazaCabecera, trazaCuerpo,
                        "la traza del cuerpo y de la cabecera tienen que coincidir"),
                () -> assertEquals(SesionInvalida.MENSAJE, campo(respuesta, "detail")));
    }

    @Test
    @DisplayName("§8 unJwtConFirmaCambiadaEs401: se altera un carácter de la firma")
    void unJwtConFirmaCambiadaEs401() throws Exception {
        String acceso = entrar();
        String manipulado = conLaFirmaCambiada(acceso);

        assertNotEquals(acceso, manipulado, "la prueba tiene que cambiar algo");

        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manipulado))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"));
    }

    @Test
    @DisplayName("§8 unaRutaProtegidaSinTokenEs401: /v1/usuarios/yo sin cabecera")
    void unaRutaProtegidaSinTokenEs401() throws Exception {
        mvc.perform(get("/v1/usuarios/yo"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"))
                .andExpect(jsonPath("$.detail").value(SesionInvalida.MENSAJE));
    }

    @Test
    @DisplayName("§8 elPreflightSigueDando200ConOrigenPermitido: CORS dentro de la cadena y origen ajeno 403")
    void elPreflightSigueDando200ConOrigenPermitido() throws Exception {
        mvc.perform(options("/v1/usuarios/yo")
                        .header(HttpHeaders.ORIGIN, ORIGEN_PERMITIDO)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        ORIGEN_PERMITIDO))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS,
                        org.hamcrest.Matchers.containsString("GET")));

        // H-03: el 200 solo no es candado (pasa con y sin cors() en la cadena). Un origen que no
        // está en la lista tiene que ser rechazado por el filtro de CORS: 403.
        mvc.perform(options("/v1/usuarios/yo")
                        .header(HttpHeaders.ORIGIN, "http://origen-no-permitido.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    // ------------------------------------------------------------------
    // §8: cerrar sesión
    // ------------------------------------------------------------------

    @Test
    @DisplayName("§8 elLogoutRevocaElRefresco: tras DELETE, refresco revocado y acceso 401 en el acto")
    void elLogoutRevocaElRefresco() throws Exception {
        MvcResult respuesta = iniciar().andExpect(status().isOk()).andReturn();
        String acceso = campo(respuesta, "token");
        String refresco = campo(respuesta, "tokenDeRefresco");
        String sid = decodificar(acceso.split("\\.")[1]).get("sid").asText();

        mvc.perform(delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isNoContent());

        assertAll(
                () -> assertNotNull(jdbc.queryForObject(
                        "SELECT revocada_en FROM identidad.sesion WHERE id = CAST(? AS uuid)",
                        java.sql.Timestamp.class, sid),
                        "el cierre revoca la sesión del sid"),
                () -> assertEquals(1, jdbc.queryForObject("""
                        SELECT count(*) FROM identidad.sesion
                        WHERE token_hash = ? AND revocada_en IS NOT NULL
                        """, Integer.class, huella(refresco)),
                        "el refresco entregado queda revocado en el acto"),
                // Decisión 194: el acceso muere en el acto; ya no hay ventana de 15 minutos.
                () -> assertEquals(401, codigoDePerfil(acceso)));
    }

    // ------------------------------------------------------------------
    // §8: el 403 con el mismo cuerpo (no se alcanza aún; se prueba el manejador)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("el 401 y el 403 de la cadena escriben el mismo cuerpo RFC 7807")
    void losManejadoresDeSeguridadEscribenRfc7807() throws Exception {
        MockHttpServletResponse sinSesion = new MockHttpServletResponse();
        new PuntoDeEntradaNoAutenticado(json).commence(null, sinSesion,
                new InsufficientAuthenticationException("sin token"));

        MockHttpServletResponse sinPermiso = new MockHttpServletResponse();
        new ManejadorDeAccesoDenegado(json).handle(null, sinPermiso,
                new AccessDeniedException("sin permiso"));

        JsonNode cuerpo401 = json.readTree(sinSesion.getContentAsByteArray());
        JsonNode cuerpo403 = json.readTree(sinPermiso.getContentAsByteArray());

        assertAll(
                () -> assertEquals(401, sinSesion.getStatus()),
                () -> assertTrue(sinSesion.getContentType().startsWith("application/problem+json")),
                () -> assertEquals("SESION_INVALIDA", cuerpo401.get("codigo").asText()),
                () -> assertEquals("https://rutaluvianos.com/errores/sesion-invalida",
                        cuerpo401.get("type").asText()),
                () -> assertNotNull(sinSesion.getHeader(FiltroDeTraza.CABECERA)),
                () -> assertEquals(403, sinPermiso.getStatus()),
                () -> assertTrue(sinPermiso.getContentType().startsWith("application/problem+json")),
                () -> assertEquals("ACCESO_DENEGADO", cuerpo403.get("codigo").asText()),
                () -> assertEquals("https://rutaluvianos.com/errores/acceso-denegado",
                        cuerpo403.get("type").asText()),
                () -> assertNotNull(sinPermiso.getHeader(FiltroDeTraza.CABECERA)));
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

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

    private org.springframework.test.web.servlet.ResultActions iniciar() throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", CORREO);
        campos.put("contrasena", CONTRASENA);
        campos.put("recordarme", false);
        campos.put("dispositivo", DISPOSITIVO);
        return mvc.perform(post("/v1/sesiones")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)));
    }

    private String entrar() throws Exception {
        return campo(iniciar().andExpect(status().isOk()).andReturn(), "token");
    }

    private int codigoDePerfil(String acceso) throws Exception {
        return mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andReturn().getResponse().getStatus();
    }

    /** JWT firmado por el mismo emisor con {@code exp} en el pasado (10 min, por la tolerancia). */
    private String jwtVencido() {
        Instant caducado = Instant.now().minus(Duration.ofMinutes(10));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(emisor)
                .subject(jdbc.queryForObject(
                        "SELECT id::text FROM identidad.usuario WHERE correo = CAST(? AS citext)",
                        String.class, CORREO))
                .claim("sid", SesionId.generar().valor().toString())
                .claim("est", "ACTIVO")
                .claim("rol", List.of())
                .issuedAt(caducado.minus(vigenciaDelAcceso))
                .expiresAt(caducado)
                .build();
        return codificador
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).type("JWT").keyId(kidDeLaAplicacion()).build(), claims))
                .getTokenValue();
    }

    private String kidDeLaAplicacion() {
        return clavesPublicas.getKeys().getFirst().getKeyID();
    }

    /**
     * El mismo token con un carácter cambiado en medio de la firma (no el último: en base64url los
     * bits sobrantes del último carácter pueden decodificar a los mismos bytes).
     */
    private static String conLaFirmaCambiada(String token) {
        String[] partes = token.split("\\.");
        String firma = partes[2];
        int posicion = firma.length() / 2;
        char cambiado = firma.charAt(posicion) == 'A' ? 'B' : 'A';
        partes[2] = firma.substring(0, posicion) + cambiado + firma.substring(posicion + 1);
        return String.join(".", partes);
    }

    private JsonNode decodificar(String tramoBase64Url) throws Exception {
        byte[] crudo = Base64.getUrlDecoder().decode(tramoBase64Url);
        return json.readTree(new String(crudo, StandardCharsets.UTF_8));
    }

    private String campo(MvcResult respuesta, String nombre) throws Exception {
        return json.readTree(respuesta.getResponse().getContentAsByteArray())
                .get(nombre).asText();
    }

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
