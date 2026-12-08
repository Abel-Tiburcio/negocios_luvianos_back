package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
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

/**
 * Las <strong>doce pruebas obligatorias</strong> de la entrega 7a (docs/69 §8), contra el contexto
 * completo, Flyway y un PostgreSQL 16 real (Testcontainers).
 *
 * <p>Se prueba por HTTP porque lo que importa es el contrato: quién recibe 201, 403, 409 o 400, qué
 * queda en {@code usuario_rol} y qué pasa con el JWT después de revocar. El índice parcial
 * {@code uq_usuario_rol_vigente} no se puede simular con dobles: se comprueba con un {@code INSERT}
 * crudo que la base lo rechaza. La doceava ({@code darDeBajaRevocaLosRoles}) vive en
 * {@code DarDeBajaUsuarioTest} porque dar de baja no tiene endpoint en esta entrega y lo que se prueba
 * es la transacción del caso de uso.</p>
 *
 * <p>El dueño inicial se siembra por SQL: alguien tiene que ser el primero, y no hay endpoint para
 * crearlo (la asignación exige ser dueño o admin). Es exactamente lo que hará la migración de arranque
 * de un negocio cuando exista el servicio {@code negocios} (docs/69 §10).</p>
 *
 * <p>Si Docker no responde, la clase se salta y el script la reporta como NO verificada: nunca se
 * finge que pasó (docs/56 §8).</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class RolesApiTest {

    private static final UUID NEGOCIO = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final String CONTRASENA = "una frase muy larga 2026";

    private static final String DUENO = "dueno@negocio.com";
    private static final String EMPLEADO = "empleado@negocio.com";
    private static final String ENCARGADO = "encargado@negocio.com";

    private static final String TEL_DUENO = "7000000001";
    private static final String TEL_EMPLEADO = "7000000002";
    private static final String TEL_ENCARGADO = "7000000003";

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

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void baseLimpia() {
        // CASCADE se lleva usuario_rol (FK a usuario) y sesion: cada prueba empieza de cero.
        jdbc.update("TRUNCATE identidad.usuario CASCADE");
        jdbc.update("TRUNCATE identidad.intento_login");
    }

    // ------------------------------------------------------------------
    // Las doce obligatorias
    // ------------------------------------------------------------------

    @Test
    @DisplayName("el dueño puede asignar encargado: 201 y la fila queda ACTIVO")
    void elDuenoPuedeAsignarEncargado() throws Exception {
        sembrarConRol(DUENO, TEL_DUENO, "dueno", NEGOCIO);
        Persona encargada = sembrarPersona(ENCARGADO, TEL_ENCARGADO);

        asignar(tokenDe(DUENO), ENCARGADO, "encargado", NEGOCIO)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rol").value("encargado"))
                .andExpect(jsonPath("$.ambito").value("NEGOCIO"))
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.usuarioId").value(encargada.id().toString()))
                .andExpect(jsonPath("$.negocioId").value(NEGOCIO.toString()));

        assertAll(
                () -> assertEquals(1, contarRoles(encargada.id(), "encargado", "ACTIVO"),
                        "la fila ACTIVO tiene que existir"),
                () -> assertEquals(1, jdbc.queryForObject("""
                        SELECT count(*) FROM identidad.usuario_rol
                        WHERE asignado_por = (SELECT id FROM identidad.usuario
                                              WHERE correo = CAST(? AS citext))
                        """, Integer.class, DUENO),
                        "asignado_por deja el rastro de quién lo dio"));
    }

    @Test
    @DisplayName("un empleado no puede asignar roles: 403 y no escribe nada")
    void unEmpleadoNoPuedeAsignarRoles() throws Exception {
        sembrarConRol(DUENO, TEL_DUENO, "dueno", NEGOCIO);
        sembrarConRol(EMPLEADO, TEL_EMPLEADO, "empleado", NEGOCIO);
        Persona otra = sembrarPersona(ENCARGADO, TEL_ENCARGADO);

        asignar(tokenDe(EMPLEADO), ENCARGADO, "encargado", NEGOCIO)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("SIN_PERMISO_PARA_ASIGNAR"))
                .andExpect(jsonPath("$.status").value(403));

        assertEquals(0, contarRoles(otra.id(), "encargado", "ACTIVO"));
    }

    @Test
    @DisplayName("nadie se asigna un rol a sí mismo: 409 aunque sea el dueño")
    void nadieSeAsignaUnRolASiMismo() throws Exception {
        Persona dueno = sembrarConRol(DUENO, TEL_DUENO, "dueno", NEGOCIO);

        asignar(tokenDe(DUENO), DUENO, "encargado", NEGOCIO)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("NO_PUEDES_ASIGNARTE_ESE_ROL"));

        assertEquals(0, contarRoles(dueno.id(), "encargado", "ACTIVO"));
    }

    @Test
    @DisplayName("el dueño no puede dar un rol de plataforma: 403")
    void elDuenoNoPuedeDarRolDePlataforma() throws Exception {
        sembrarConRol(DUENO, TEL_DUENO, "dueno", NEGOCIO);
        Persona empleada = sembrarPersona(EMPLEADO, TEL_EMPLEADO);

        asignar(tokenDe(DUENO), EMPLEADO, "admin", null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("SIN_PERMISO_PARA_ASIGNAR"));

        assertEquals(0, contarRoles(empleada.id(), "admin", "ACTIVO"));
    }

    @Test
    @DisplayName("un rol de negocio sin negocioId es inválido: 400")
    void unRolDeNegocioSinNegocioIdEsInvalido() throws Exception {
        sembrarConRol(DUENO, TEL_DUENO, "dueno", NEGOCIO);
        Persona empleada = sembrarPersona(EMPLEADO, TEL_EMPLEADO);

        asignar(tokenDe(DUENO), EMPLEADO, "encargado", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AMBITO_INVALIDO"));

        assertEquals(0, contarRoles(empleada.id(), "encargado", "ACTIVO"));
    }

    @Test
    @DisplayName("no se puede asignar dos veces el mismo rol: 409 y el índice parcial muerde en la base")
    void noSePuedeAsignarDosVecesElMismoRol() throws Exception {
        sembrarConRol(DUENO, TEL_DUENO, "dueno", NEGOCIO);
        Persona empleada = sembrarPersona(EMPLEADO, TEL_EMPLEADO);

        asignar(tokenDe(DUENO), EMPLEADO, "encargado", NEGOCIO)
                .andExpect(status().isCreated());
        asignar(tokenDe(DUENO), EMPLEADO, "encargado", NEGOCIO)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ROL_YA_ASIGNADO"));

        assertEquals(1, contarRoles(empleada.id(), "encargado", "ACTIVO"));

        // El caso de uso ya lo detecta; esto comprueba la red de seguridad de la base:
        // dos ACTIVO iguales en el mismo ámbito no entran ni por SQL.
        DataAccessException choque = assertThrows(DataAccessException.class,
                () -> insertarRol(empleada.id(), NEGOCIO, "encargado"));
        SQLException causa = causaSql(choque);
        assertAll(
                () -> assertNotNull(causa, "la violación tiene que venir de PostgreSQL"),
                () -> assertEquals("23505", causa.getSQLState(), "unicidad violada"),
                () -> assertTrue(causa.getMessage().contains("uq_usuario_rol_vigente"),
                        "el índice que muerde es uq_usuario_rol_vigente"));
    }

    @Test
    @DisplayName("puedeVender es true con un rol de negocio vigente (cierra la decisión 139)")
    void puedeVenderEsTrueConRolDeNegocio() throws Exception {
        sembrarConRol(DUENO, TEL_DUENO, "dueno", NEGOCIO);
        sembrarPersona(EMPLEADO, TEL_EMPLEADO);

        asignar(tokenDe(DUENO), EMPLEADO, "encargado", NEGOCIO)
                .andExpect(status().isCreated());

        MvcResult sesion = login(EMPLEADO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puedeVender").value(true))
                .andReturn();
        String acceso = campo(sesion, "token");

        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puedeVender").value(true));
    }

    @Test
    @DisplayName("puedeVender es false sin rol: el de hoy sigue valiendo")
    void puedeVenderEsFalseSinRol() throws Exception {
        sembrarPersona(EMPLEADO, TEL_EMPLEADO);

        MvcResult sesion = login(EMPLEADO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puedeVender").value(false))
                .andReturn();
        String acceso = campo(sesion, "token");

        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puedeVender").value(false));
        mvc.perform(get("/v1/usuarios/yo/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", hasSize(0)));
    }

    @Test
    @DisplayName("revocar deja de dar permiso: la fila queda REVOCADA y el siguiente login no vende")
    void revocarDejaDeDarPermiso() throws Exception {
        sembrarConRol(DUENO, TEL_DUENO, "dueno", NEGOCIO);
        sembrarPersona(EMPLEADO, TEL_EMPLEADO);

        MvcResult creado = asignar(tokenDe(DUENO), EMPLEADO, "encargado", NEGOCIO)
                .andExpect(status().isCreated())
                .andReturn();
        UUID idRol = UUID.fromString(campo(creado, "id"));

        login(EMPLEADO).andExpect(status().isOk())
                .andExpect(jsonPath("$.puedeVender").value(true));

        mvc.perform(delete("/v1/roles/{id}", idRol)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDe(DUENO)))
                .andExpect(status().isNoContent());

        Map<String, Object> guardado = jdbc.queryForMap(
                "SELECT estado, hasta FROM identidad.usuario_rol WHERE id = ?", idRol);
        assertEquals("REVOCADO", guardado.get("estado"), "no se borra: se revoca (regla 7)");
        assertNotNull(guardado.get("hasta"), "un revocado queda con su fecha de fin");

        // La sesión vieja murió (lo prueba la otra prueba); una nueva ya no vende.
        MvcResult sesion = login(EMPLEADO).andExpect(status().isOk())
                .andExpect(jsonPath("$.puedeVender").value(false))
                .andReturn();
        String acceso = campo(sesion, "token");
        mvc.perform(get("/v1/usuarios/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puedeVender").value(false));
    }

    @Test
    @DisplayName("el token lleva los roles: el claim rol trae el código y su ámbito")
    void elTokenLlevaLosRoles() throws Exception {
        sembrarConRol(DUENO, TEL_DUENO, "dueno", NEGOCIO);
        sembrarPersona(EMPLEADO, TEL_EMPLEADO);

        asignar(tokenDe(DUENO), EMPLEADO, "encargado", NEGOCIO)
                .andExpect(status().isCreated());

        String acceso = tokenDe(EMPLEADO);
        JsonNode claims = claimsDe(acceso);
        JsonNode roles = claims.get("rol");

        assertAll(
                () -> assertNotNull(roles, "el claim rol viaja siempre, aunque vaya vacío"),
                () -> assertEquals(1, roles.size(), "un rol vigente, una entrada"),
                () -> assertEquals("encargado:%s".formatted(NEGOCIO),
                        roles.iterator().next().asText(),
                        "el rol va con su código y su ámbito"),
                () -> assertFalse(claims.toString().contains(EMPLEADO),
                        "el correo no viaja en el token"));
    }

    @Test
    @DisplayName("revocar un rol mata la sesión en el acto: el mismo token pasa a 401")
    void revocarUnRolMataLaSesionEnElActo() throws Exception {
        sembrarConRol(DUENO, TEL_DUENO, "dueno", NEGOCIO);
        sembrarPersona(EMPLEADO, TEL_EMPLEADO);

        MvcResult creado = asignar(tokenDe(DUENO), EMPLEADO, "encargado", NEGOCIO)
                .andExpect(status().isCreated())
                .andReturn();
        UUID idRol = UUID.fromString(campo(creado, "id"));

        String acceso = tokenDe(EMPLEADO);
        mvc.perform(get("/v1/usuarios/yo/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", hasSize(1)));

        mvc.perform(delete("/v1/roles/{id}", idRol)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDe(DUENO)))
                .andExpect(status().isNoContent());

        // El JWT sigue dentro de su vigencia, pero su sid está en la lista negra (decisión 197).
        mvc.perform(get("/v1/usuarios/yo/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/v1/usuarios/yo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acceso))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------
    // Peticiones y datos de prueba
    // ------------------------------------------------------------------

    private Persona sembrarPersona(String correo, String telefono) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", "Ana");
        campos.put("apellidos", "Prueba");
        campos.put("correo", correo);
        campos.put("telefono", telefono);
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
                """, correo);
        UUID id = jdbc.queryForObject(
                "SELECT id FROM identidad.usuario WHERE correo = CAST(? AS citext)",
                UUID.class, correo);
        return new Persona(id, correo);
    }

    /** Persona ACTIVA con el rol ya sembrado por SQL: el primer dueño no tiene quién se lo dé. */
    private Persona sembrarConRol(String correo, String telefono, String rol, UUID negocio)
            throws Exception {
        Persona persona = sembrarPersona(correo, telefono);
        insertarRol(persona.id(), negocio, rol);
        return persona;
    }

    private UUID insertarRol(UUID usuarioId, UUID negocioId, String rol) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO identidad.usuario_rol (
                    id, usuario_id, negocio_id, rol, estado, desde, creado_en, actualizado_en)
                VALUES (?, ?, CAST(? AS uuid), ?, 'ACTIVO', now() - interval '1 minute',
                        now(), now())
                """, id, usuarioId, negocioId == null ? null : negocioId.toString(), rol);
        return id;
    }

    private ResultActions login(String correo) throws Exception {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("correo", correo);
        campos.put("contrasena", CONTRASENA);
        campos.put("recordarme", false);
        campos.put("dispositivo", "Pruebas de roles");
        return mvc.perform(post("/v1/sesiones")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(campos)));
    }

    private String tokenDe(String correo) throws Exception {
        return campo(login(correo).andExpect(status().isOk()).andReturn(), "token");
    }

    private ResultActions asignar(String token, String correo, String rol, UUID negocio)
            throws Exception {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("correo", correo);
        cuerpo.put("rol", rol);
        if (negocio != null) {
            cuerpo.put("negocioId", negocio.toString());
        }
        return mvc.perform(post("/v1/roles")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(cuerpo)));
    }

    private int contarRoles(UUID usuarioId, String rol, String estado) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM identidad.usuario_rol
                WHERE usuario_id = ? AND rol = ? AND estado = ?
                """, Integer.class, usuarioId, rol, estado);
    }

    private String campo(MvcResult respuesta, String nombre) throws Exception {
        return json.readTree(respuesta.getResponse().getContentAsByteArray())
                .get(nombre).asText();
    }

    /** Los claims del JWT sin pedirle nada a Spring: base64url del tramo del medio. */
    private JsonNode claimsDe(String jwt) throws Exception {
        String carga = jwt.split("\\.")[1];
        byte[] decodificado = Base64.getUrlDecoder().decode(carga.getBytes(StandardCharsets.UTF_8));
        return json.readTree(decodificado);
    }

    /** Desenvuelve hasta el SQLException: JdbcTemplate envuelve la violación de PostgreSQL. */
    private static SQLException causaSql(Throwable error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql) {
                return sql;
            }
        }
        return null;
    }

    /** Lo que devuelve sembrar: el id es lo que se consulta y el correo lo que se usa para entrar. */
    private record Persona(UUID id, String correo) {
    }
}
