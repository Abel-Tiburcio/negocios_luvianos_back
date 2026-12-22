package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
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
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.util.Base64URL;

import mx.rutaluvianos.identidad.AplicacionIdentidad;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;

/**
 * Cambio J (docs/83 §2, decisiones 241 y 255): el JWT de acceso se firma con RS256 y se valida solo
 * con la clave pública. Cada prueba lleva el número del caso (J1 a J15) escrito desde la
 * especificación, no desde el código.
 *
 * <p>Corre contra el contexto completo y un PostgreSQL 16 real. Los tokens de abuso se fabrican a
 * mano con Nimbus, <strong>con los claims de un acceso legítimo</strong> (mismo {@code sid}, mismo
 * emisor, vigentes) y, cuando aplica, con el {@code kid} correcto: así lo único que puede hacer que
 * se rechacen es el algoritmo o la firma, que es lo que cada caso quiere comprobar. Si el
 * decodificador volviera a aceptar HS256, a {@code none} o a un {@code kid} cualquiera, estas
 * pruebas fallan.</p>
 *
 * <p>J10 (arranque sin clave) y J11 (la clave no sale en los registros al arrancar) están en
 * {@code ConfiguracionDeTokensJwtTest}; J13 (cierre de las sesiones previas) en
 * {@code MigracionV6Test}; J15 es correr todo el conjunto.</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@Testcontainers(disabledWithoutDocker = true)
class Rs256JwtApiTest {

    private static final String CORREO = "rs256.sesion@correo.com";
    private static final String CONTRASENA = "frase larga rs256 2026";
    private static final String TELEFONO = "7891234577";
    private static final String NOMBRE = "Diana";
    private static final String APELLIDOS = "Salgado Peña";
    private static final String DISPOSITIVO = "Chrome en Android";
    private static final String RUTA_PROTEGIDA = "/v1/usuarios/yo";

    private static final long QUINCE_MINUTOS = 900L;
    private static final Set<String> CLAIMS_ESPERADOS =
            Set.of("iss", "sub", "sid", "est", "rol", "iat", "exp");
    private static final Set<String> PARAMETROS_PRIVADOS =
            Set.of("d", "p", "q", "dp", "dq", "qi", "oth", "k");

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("rutaluvianos")
                    .withUsername("rutaluvianos")
                    .withPassword("rutaluvianos_dev");

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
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
    private JWKSet clavesPublicas;

    @Autowired
    private JwtDecoder decodificador;

    @Value("${rutaluvianos.jwt.emisor}")
    private String emisor;

    @BeforeEach
    void baseLimpia() throws Exception {
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
        registrarYActivar();
    }

    // ------------------------------------------------------------------
    // J1 a J3: el token legítimo
    // ------------------------------------------------------------------

    @Test
    @DisplayName("J1: el acceso trae alg=RS256, typ=JWT y un kid que es el de la clave publicada")
    void j1_cabeceraConAlgTypYKid() throws Exception {
        String acceso = entrar();
        JsonNode cabecera = tramo(acceso, 0);

        assertAll(
                () -> assertEquals(3, acceso.split("\\.").length),
                () -> assertEquals("RS256", cabecera.get("alg").asText()),
                () -> assertEquals("JWT", cabecera.get("typ").asText()),
                () -> assertTrue(cabecera.hasNonNull("kid") && !cabecera.get("kid").asText().isBlank(),
                        "falta el kid"),
                () -> assertEquals(kid(), cabecera.get("kid").asText(),
                        "el kid del token es el de la clave que publica el JWKS"));
    }

    @Test
    @DisplayName("J1: la firma del acceso verifica con la clave pública publicada (no con otra)")
    void j1_laFirmaVerificaConLaPublicaDelJwks() throws Exception {
        String acceso = entrar();
        RSAPublicKey desdeElJwks = publicaDelEndpoint();

        JwtDecoder soloConLaPublica = NimbusJwtDecoder.withPublicKey(desdeElJwks).build();

        assertEquals(entrarSub(acceso), soloConLaPublica.decode(acceso).getSubject());
    }

    @Test
    @DisplayName("J2: un token RS256 válido llega a GET /v1/usuarios/yo y da 200 con los datos de siempre")
    void j2_tokenValidoDa200() throws Exception {
        mvc.perform(get(RUTA_PROTEGIDA).header(HttpHeaders.AUTHORIZATION, "Bearer " + entrar()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value(NOMBRE))
                .andExpect(jsonPath("$.apellidos").value(APELLIDOS))
                .andExpect(jsonPath("$.correo").value(CORREO))
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.correoVerificado").value(true))
                .andExpect(jsonPath("$.telefonoVerificado").value(true));
    }

    @Test
    @DisplayName("J3: el cuerpo sigue sin datos personales, con sid y exp-iat de 15 minutos")
    void j3_cuerpoSinDatosPersonalesYConVigencia() throws Exception {
        String acceso = entrar();
        JsonNode claims = tramo(acceso, 1);
        String crudo = new String(Base64.getUrlDecoder().decode(acceso.split("\\.")[1]),
                StandardCharsets.UTF_8).toLowerCase();

        assertAll(
                () -> assertEquals(CLAIMS_ESPERADOS, camposDe(claims),
                        "los claims son exactamente los de docs/70 §3.1"),
                () -> assertTrue(claims.hasNonNull("sid")),
                () -> assertEquals(QUINCE_MINUTOS, claims.get("exp").asLong() - claims.get("iat").asLong()),
                () -> assertFalse(crudo.contains(CORREO)),
                () -> assertFalse(crudo.contains(TELEFONO)),
                () -> assertFalse(crudo.contains(NOMBRE.toLowerCase())),
                () -> assertFalse(crudo.contains("salgado")),
                () -> assertFalse(crudo.contains("correo")));
        // Con el perfil qa la vigencia es de 12 h: JwtDelPerfilQaTest.
    }

    // ------------------------------------------------------------------
    // J4 a J9: abuso
    // ------------------------------------------------------------------

    @Test
    @DisplayName("J4 [abuso]: un token HS256 (el esquema viejo) es 401 SESION_INVALIDA, incluso con claims y kid buenos")
    void j4_tokenHs256Es401() throws Exception {
        JsonNode claims = tramo(entrar(), 1);
        byte[] secretoViejo = "secreto-del-esquema-viejo-de-32-bytes!!".getBytes(StandardCharsets.UTF_8);

        String sinKid = firmarHmac(claims, null, secretoViejo);
        String conKid = firmarHmac(claims, kid(), secretoViejo);

        for (String hs256 : List.of(sinKid, conKid)) {
            assertEquals("HS256", tramo(hs256, 0).get("alg").asText(), "la prueba tiene que fabricar HS256");
            rechazado(hs256);
        }
    }

    @Test
    @DisplayName("J5 [abuso]: alg=none sin firma es 401, con y sin kid, y con la firma de un token bueno pegada")
    void j5_algNoneEs401() throws Exception {
        String acceso = entrar();
        JsonNode claims = tramo(acceso, 1);
        String cuerpo = b64(json.writeValueAsBytes(claims));

        String sinFirma = b64("{\"alg\":\"none\",\"typ\":\"JWT\",\"kid\":\"%s\"}".formatted(kid())) + "." + cuerpo + ".";
        String sinKid = b64("{\"alg\":\"none\",\"typ\":\"JWT\"}") + "." + cuerpo + ".";
        String conFirmaAjena = "%s.%s.%s".formatted(
                b64("{\"alg\":\"none\",\"typ\":\"JWT\",\"kid\":\"%s\"}".formatted(kid())),
                cuerpo, acceso.split("\\.")[2]);
        String mayusculas = "%s.%s.".formatted(
                b64("{\"alg\":\"NONE\",\"typ\":\"JWT\",\"kid\":\"%s\"}".formatted(kid())), cuerpo);

        for (String token : List.of(sinFirma, sinKid, conFirmaAjena, mayusculas)) {
            rechazado(token);
        }
    }

    @Test
    @DisplayName("J6 [abuso]: un RS256 firmado con otra clave es 401, aunque lleve el kid correcto")
    void j6_firmadoConOtraClaveEs401() throws Exception {
        JsonNode claims = tramo(entrar(), 1);
        KeyPair ajeno = ClavesDeJwtDePrueba.otroPar();

        rechazado(firmarRsa(claims, kid(), ajeno));
        rechazado(firmarRsa(claims, "otro-kid", ajeno));
        // Control: con la clave de la aplicación ese mismo cuerpo SÍ pasa; si no, la prueba no probaría nada.
        mvc.perform(get(RUTA_PROTEGIDA).header(HttpHeaders.AUTHORIZATION, "Bearer "
                        + firmarRsa(claims, kid(), new KeyPair(ClavesDeJwtDePrueba.publica(),
                        ClavesDeJwtDePrueba.privada()))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("J7 [abuso]: HS256 firmado usando la clave pública como secreto (confusión de algoritmo) es 401")
    void j7_confusionDeAlgoritmoEs401() throws Exception {
        JsonNode claims = tramo(entrar(), 1);
        RSAPublicKey publica = publicaDelEndpoint();
        String pem = "-----BEGIN PUBLIC KEY-----\n%s\n-----END PUBLIC KEY-----\n".formatted(
                Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8))
                        .encodeToString(publica.getEncoded()));

        List<byte[]> secretos = List.of(
                publica.getEncoded(),
                pem.getBytes(StandardCharsets.UTF_8),
                publica.getModulus().toByteArray());

        for (byte[] secreto : secretos) {
            rechazado(firmarHmac(claims, kid(), secreto));
            rechazado(firmarHmac(claims, null, secreto));
        }
    }

    @Test
    @DisplayName("J8 [abuso]: cambiar una letra del contenido de un token válido es 401")
    void j8_contenidoAlteradoEs401() throws Exception {
        String acceso = entrar();
        String[] partes = acceso.split("\\.");

        // Una letra del contenido en base64url (en medio, no la última).
        int medio = partes[1].length() / 2;
        char cambiada = partes[1].charAt(medio) == 'A' ? 'B' : 'A';
        String letra = partes[0] + "." + partes[1].substring(0, medio) + cambiada
                + partes[1].substring(medio + 1) + "." + partes[2];
        assertNotEquals(acceso, letra);
        rechazado(letra);

        // Escalada de privilegios: el contenido sigue siendo JSON válido, solo se añade un rol.
        JsonNode original = tramo(acceso, 1);
        Map<String, Object> modificado = json.convertValue(original, new com.fasterxml.jackson.core.type.TypeReference<>() { });
        modificado.put("rol", List.of("admin"));
        rechazado(partes[0] + "." + b64(json.writeValueAsBytes(modificado)) + "." + partes[2]);

        // Y la cabecera: cambiar el kid conservando la firma.
        rechazado(b64("{\"alg\":\"RS256\",\"typ\":\"JWT\",\"kid\":\"otro\"}") + "." + partes[1] + "." + partes[2]);
    }

    @Test
    @DisplayName("J8: cambiar una letra de la firma es 401")
    void j8_firmaAlteradaEs401() throws Exception {
        String acceso = entrar();
        String[] partes = acceso.split("\\.");
        int medio = partes[2].length() / 2;
        char cambiada = partes[2].charAt(medio) == 'A' ? 'B' : 'A';
        rechazado(partes[0] + "." + partes[1] + "."
                + partes[2].substring(0, medio) + cambiada + partes[2].substring(medio + 1));
    }

    @Test
    @DisplayName("J9: un token RS256 vencido, bien firmado con la clave real, es 401 con el cuerpo de siempre")
    void j9_tokenVencidoEs401ConElCuerpoDeSiempre() throws Exception {
        Instant caducado = Instant.now().minus(Duration.ofMinutes(10));
        Map<String, Object> claims = reclamosDe(entrar());
        claims.put("iat", caducado.minusSeconds(QUINCE_MINUTOS).getEpochSecond());
        claims.put("exp", caducado.getEpochSecond());
        String vencido = firmarRsa(claims, kid(), new KeyPair(ClavesDeJwtDePrueba.publica(), ClavesDeJwtDePrueba.privada()));

        MvcResult respuesta = mvc.perform(get(RUTA_PROTEGIDA).header(HttpHeaders.AUTHORIZATION, "Bearer " + vencido))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"))
                .andExpect(jsonPath("$.type").value("https://rutaluvianos.com/errores/sesion-invalida"))
                .andExpect(jsonPath("$.detail").value(SesionInvalida.MENSAJE))
                .andReturn();
        assertNotNull(respuesta.getResponse().getHeader(FiltroDeTraza.CABECERA));
    }

    @Test
    @DisplayName("[abuso] PS256, RS384 y RS512 firmados con la clave REAL y el kid correcto son 401: solo RS256")
    void otrosAlgoritmosRsaFirmadosConLaClaveRealSon401() throws Exception {
        Map<String, Object> claims = reclamosDe(entrar());
        KeyPair propio = new KeyPair(ClavesDeJwtDePrueba.publica(), ClavesDeJwtDePrueba.privada());

        // Control: el mismo cuerpo, misma clave y mismo kid con RS256 SÍ pasa; lo único que cambia es el alg.
        mvc.perform(get(RUTA_PROTEGIDA).header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + firmarRsa(claims, kid(), propio, JWSAlgorithm.RS256)))
                .andExpect(status().isOk());

        for (JWSAlgorithm otro : List.of(JWSAlgorithm.PS256, JWSAlgorithm.RS384, JWSAlgorithm.RS512)) {
            String token = firmarRsa(claims, kid(), propio, otro);
            assertEquals(otro.getName(), tramo(token, 0).get("alg").asText());
            rechazado(token);
        }
    }

    @Test
    @DisplayName("[abuso] un RS256 bien firmado pero SIN kid es 401 (el kid es obligatorio)")
    void tokenSinKidEs401() throws Exception {
        Map<String, Object> claims = reclamosDe(entrar());
        rechazado(firmarRsa(claims, null, new KeyPair(ClavesDeJwtDePrueba.publica(), ClavesDeJwtDePrueba.privada())));
    }

    @Test
    @DisplayName("[abuso] un RS256 bien firmado con un kid desconocido es 401")
    void tokenConKidDesconocidoEs401() throws Exception {
        Map<String, Object> claims = reclamosDe(entrar());
        KeyPair propio = new KeyPair(ClavesDeJwtDePrueba.publica(), ClavesDeJwtDePrueba.privada());
        rechazado(firmarRsa(claims, "kid-que-no-existe", propio));
        rechazado(firmarRsa(claims, "", propio));
    }

    @Test
    @DisplayName("[abuso] un RS256 con otro emisor es 401 aunque la firma sea buena")
    void tokenConOtroEmisorEs401() throws Exception {
        Map<String, Object> claims = reclamosDe(entrar());
        claims.put("iss", "otro-servicio");
        rechazado(firmarRsa(claims, kid(), new KeyPair(ClavesDeJwtDePrueba.publica(), ClavesDeJwtDePrueba.privada())));
    }

    @Test
    @DisplayName("[abuso] un token cerrado (logout) sigue muriendo en el acto con RS256")
    void tokenCerradoMuereEnElActo() throws Exception {
        String acceso = entrar();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/v1/sesiones/actual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isNoContent());
        rechazado(acceso);
    }

    // ------------------------------------------------------------------
    // J11 y J12
    // ------------------------------------------------------------------

    @Test
    @DisplayName("J11: al firmar, ni la clave privada ni el token entero aparecen en los registros")
    void j11_nadaSensibleEnLosRegistros(CapturedOutput salida) throws Exception {
        String acceso = entrar();
        // También un token malo y uno vencido: los caminos de error no deben volcarlo.
        rechazado(acceso + "x");
        String[] partes = acceso.split("\\.");
        String pem = ClavesDeJwtDePrueba.pem();
        String cuerpoDelPem = pem.replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");

        String registros = salida.getAll();
        assertAll(
                () -> assertFalse(registros.contains(acceso), "el token entero salió en un registro"),
                () -> assertFalse(registros.contains(partes[2]), "la firma del token salió en un registro"),
                () -> assertFalse(registros.contains(partes[1]), "el cuerpo del token salió en un registro"),
                () -> assertFalse(registros.contains(cuerpoDelPem.substring(40, 100)),
                        "un trozo de la clave privada salió en un registro"),
                () -> assertFalse(registros.contains("PRIVATE KEY")));
    }

    @Test
    @DisplayName("J12: el JWKS es público, devuelve solo la pública con su kid y ningún dato privado")
    void j12_jwksPublicoSinPrivada() throws Exception {
        MvcResult respuesta = mvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();
        String cuerpo = respuesta.getResponse().getContentAsString();
        JsonNode raiz = json.readTree(cuerpo);
        JsonNode clave = raiz.at("/keys/0");

        RSAPrivateCrtKey privada = (RSAPrivateCrtKey) ClavesDeJwtDePrueba.privada();
        String privadoEnBase64Url = Base64URL.encode(privada.getPrivateExponent()).toString();
        String primoEnBase64Url = Base64URL.encode(privada.getPrimeP()).toString();
        String pemPrivado = ClavesDeJwtDePrueba.pem().replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");

        assertAll(
                () -> assertEquals(1, raiz.get("keys").size()),
                () -> assertEquals("RSA", clave.get("kty").asText()),
                () -> assertEquals("sig", clave.get("use").asText()),
                () -> assertEquals("RS256", clave.get("alg").asText()),
                () -> assertEquals(kid(), clave.get("kid").asText()),
                () -> assertEquals(Base64URL.encode(ClavesDeJwtDePrueba.publica().getPublicExponent()).toString(),
                        clave.get("e").asText()),
                () -> assertEquals(Base64URL.encode(ClavesDeJwtDePrueba.publica().getModulus()).toString(),
                        clave.get("n").asText()),
                () -> assertEquals(kidDelToken(), clave.get("kid").asText(),
                        "el kid del JWKS es el que lleva el token emitido"),
                () -> assertFalse(cuerpo.contains(privadoEnBase64Url), "filtró el exponente privado"),
                () -> assertFalse(cuerpo.contains(primoEnBase64Url), "filtró un primo de la clave privada"),
                () -> assertFalse(cuerpo.contains(pemPrivado.substring(30, 90))),
                () -> assertFalse(cuerpo.contains("PRIVATE")));
        for (String parametro : PARAMETROS_PRIVADOS) {
            assertFalse(clave.has(parametro), "el JWKS trae el parámetro privado «%s»".formatted(parametro));
        }
    }

    @Test
    @DisplayName("J12: el JWKS se sirve sin autenticación, incluso con un Bearer vencido o roto")
    void j12_jwksNoPideAutenticacion() throws Exception {
        mvc.perform(get("/.well-known/jwks.json")).andExpect(status().isOk());
        mvc.perform(get("/.well-known/jwks.json").header(HttpHeaders.AUTHORIZATION, "Bearer basura"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kid").value(kid()));
    }

    @Test
    @DisplayName("J12: el JWKS solo se lee (GET): POST no escribe nada")
    void j12_jwksNoAceptaEscritura() throws Exception {
        int estado = mvc.perform(post("/.well-known/jwks.json")).andReturn().getResponse().getStatus();
        assertTrue(estado == 401 || estado == 403 || estado == 405, "POST al JWKS devolvió " + estado);
    }

    // ------------------------------------------------------------------
    // J14
    // ------------------------------------------------------------------

    @Test
    @DisplayName("J14: refrescar devuelve un acceso nuevo en RS256 con kid; el refresco sigue opaco y hasheado")
    void j14_refrescoEntregaAccesoRs256() throws Exception {
        MvcResult login = iniciar().andExpect(status().isOk()).andReturn();
        String refrescoViejo = campo(login, "tokenDeRefresco");

        MvcResult respuesta = mvc.perform(post("/v1/sesiones/refrescar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("tokenDeRefresco", refrescoViejo))))
                .andExpect(status().isOk())
                .andReturn();
        String acceso = campo(respuesta, "token");
        String refrescoNuevo = campo(respuesta, "tokenDeRefresco");
        JsonNode cabecera = tramo(acceso, 0);

        assertAll(
                () -> assertEquals("RS256", cabecera.get("alg").asText()),
                () -> assertEquals("JWT", cabecera.get("typ").asText()),
                () -> assertEquals(kid(), cabecera.get("kid").asText()),
                () -> assertEquals(QUINCE_MINUTOS,
                        tramo(acceso, 1).get("exp").asLong() - tramo(acceso, 1).get("iat").asLong()),
                () -> assertNotEquals(refrescoViejo, refrescoNuevo),
                () -> assertTrue(refrescoNuevo.matches("[A-Za-z0-9_-]{43}"), "el refresco sigue siendo opaco"),
                () -> assertFalse(refrescoNuevo.contains(".")),
                () -> assertEquals(1, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion WHERE token_hash = ?",
                        Integer.class, huella(refrescoNuevo)), "en la base va el SHA-256 del refresco"),
                () -> assertEquals(0, jdbc.queryForObject(
                        "SELECT count(*) FROM identidad.sesion WHERE token_hash = ?",
                        Integer.class, refrescoNuevo)));
        mvc.perform(get(RUTA_PROTEGIDA).header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    /** Un token que no debe pasar: 401 con el cuerpo de siempre. */
    private void rechazado(String token) throws Exception {
        mvc.perform(get(RUTA_PROTEGIDA).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.codigo").value("SESION_INVALIDA"))
                .andExpect(jsonPath("$.detail").value(SesionInvalida.MENSAJE));
    }

    private String kid() {
        return clavesPublicas.getKeys().getFirst().getKeyID();
    }

    private String kidDelToken() throws Exception {
        return tramo(entrar(), 0).get("kid").asText();
    }

    private String entrarSub(String acceso) throws Exception {
        return tramo(acceso, 1).get("sub").asText();
    }

    private RSAPublicKey publicaDelEndpoint() throws Exception {
        String cuerpo = mvc.perform(get("/.well-known/jwks.json")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return (RSAPublicKey) ((RSAKey) JWKSet.parse(cuerpo).getKeys().getFirst()).toPublicKey();
    }

    private String firmarHmac(JsonNode claims, String kid, byte[] secreto) throws JOSEException {
        JWSHeader.Builder cabecera = new JWSHeader.Builder(JWSAlgorithm.HS256)
                .type(com.nimbusds.jose.JOSEObjectType.JWT);
        if (kid != null) {
            cabecera.keyID(kid);
        }
        JWSObject objeto = new JWSObject(cabecera.build(), new Payload(claims.toString()));
        objeto.sign(new MACSigner(secreto));
        return objeto.serialize();
    }

    private String firmarRsa(JsonNode claims, String kid, KeyPair par) throws Exception {
        return firmarRsa(json.convertValue(claims, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() { }),
                kid, par);
    }

    private String firmarRsa(Map<String, Object> claims, String kid, KeyPair par) throws Exception {
        return firmarRsa(claims, kid, par, JWSAlgorithm.RS256);
    }

    private String firmarRsa(Map<String, Object> claims, String kid, KeyPair par, JWSAlgorithm algoritmo)
            throws Exception {
        JWSHeader.Builder cabecera = new JWSHeader.Builder(algoritmo)
                .type(com.nimbusds.jose.JOSEObjectType.JWT);
        if (kid != null) {
            cabecera.keyID(kid);
        }
        JWSObject objeto = new JWSObject(cabecera.build(), new Payload(json.writeValueAsString(claims)));
        objeto.sign(new RSASSASigner(par.getPrivate()));
        return objeto.serialize();
    }

    private Map<String, Object> reclamosDe(String acceso) throws Exception {
        return json.convertValue(tramo(acceso, 1), new com.fasterxml.jackson.core.type.TypeReference<>() { });
    }

    private static Set<String> camposDe(JsonNode nodo) {
        Set<String> nombres = new java.util.HashSet<>();
        nodo.fieldNames().forEachRemaining(nombres::add);
        return nombres;
    }

    private static String b64(String texto) {
        return b64(texto.getBytes(StandardCharsets.UTF_8));
    }

    private static String b64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private JsonNode tramo(String token, int indice) throws Exception {
        return json.readTree(new String(Base64.getUrlDecoder().decode(token.split("\\.")[indice]),
                StandardCharsets.UTF_8));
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

    private ResultActions iniciar() throws Exception {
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

    private String campo(MvcResult respuesta, String nombre) throws Exception {
        return json.readTree(respuesta.getResponse().getContentAsByteArray()).get(nombre).asText();
    }

    private static String huella(String valor) throws Exception {
        return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(valor.getBytes(StandardCharsets.UTF_8)));
    }
}
