package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/**
 * Aislamiento entre negocios de punta a punta (docs/84 C23 y C24): token RS256 real validado por JWKS, PostgreSQL real
 * con dos negocios reales, el rol de la aplicación sin BYPASSRLS y la RLS forzada. El único endpoint es el de prueba
 * del paso 1: crear un producto borrador y listar los propios.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AislamientoApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final Par PAR = TokensDePrueba.nuevoPar();

    private static UUID negocioA;
    private static UUID negocioB;
    private static UUID negocioC;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.jwt.jwks-cache-ttl", () -> "PT1H");
        registro.add("rutaluvianos.listado.maximo", () -> "3");
    }

    @BeforeAll
    static void negocios() {
        negocioA = EscenarioDeApi.crearNegocioActivo(BASE, "Abarrotes Doña Mary");
        negocioB = EscenarioDeApi.crearNegocioActivo(BASE, "Abarrotes Doña Mary");
        negocioC = EscenarioDeApi.crearNegocioActivo(BASE, "Tortillería La Luvianense");
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private static String bearer(String... roles) {
        return "Bearer %s".formatted(TokensDePrueba.acceso(PAR, roles));
    }

    private static String bearerDe(UUID usuario, String... roles) {
        return "Bearer %s".formatted(TokensDePrueba.acceso(PAR, usuario, roles));
    }

    private static String duenoDe(UUID negocio) {
        return "dueno:%s".formatted(negocio);
    }

    private MvcResult crear(String autorizacion, UUID negocio, String nombre) throws Exception {
        return mvc.perform(post("/v1/negocios/%s/productos".formatted(negocio))
                .header("Authorization", autorizacion)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"%s\"}".formatted(nombre))).andReturn();
    }

    private JsonNode listar(String autorizacion, UUID negocio) throws Exception {
        MvcResult r = mvc.perform(get("/v1/negocios/%s/productos".formatted(negocio)).header("Authorization", autorizacion))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(r.getResponse().getContentAsString());
    }

    private static List<String> nombres(JsonNode lista) {
        List<String> nombres = new ArrayList<>();
        lista.get("productos").forEach(p -> nombres.add(p.get("nombre").asText()));
        return nombres;
    }

    // ---------------------------------------------------------------- C24 (aislamiento) ------------------------------

    @Test
    void c24_cada_negocio_lista_solo_los_suyos() throws Exception {
        UUID a = EscenarioDeApi.crearNegocioActivo(BASE, "Papelería A");
        UUID b = EscenarioDeApi.crearNegocioActivo(BASE, "Papelería B");
        String duenoA = bearer(duenoDe(a));
        String duenoB = bearer(duenoDe(b));
        assertThat(crear(duenoA, a, "Cuaderno de A").getResponse().getStatus()).isEqualTo(201);
        assertThat(crear(duenoA, a, "Lápiz de A").getResponse().getStatus()).isEqualTo(201);
        assertThat(crear(duenoB, b, "Pluma de B").getResponse().getStatus()).isEqualTo(201);

        assertThat(nombres(listar(duenoA, a))).containsExactlyInAnyOrder("Cuaderno de A", "Lápiz de A");
        assertThat(nombres(listar(duenoB, b))).containsExactly("Pluma de B");
        // La base de verdad: 3 productos en total entre los dos negocios.
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE negocio_id IN ('%s','%s')"
                .formatted(a, b))).isEqualTo(3);
    }

    @Test
    void el_producto_nace_en_borrador_en_el_negocio_de_la_ruta_y_sin_costo() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivo(BASE, "Mercería");
        mvc.perform(post("/v1/negocios/%s/productos".formatted(negocio))
                .header("Authorization", bearer(duenoDe(negocio)))
                .contentType(MediaType.APPLICATION_JSON)
                // El negocio del cuerpo se ignora: manda la ruta (que se contrasta con el token).
                .content("{\"nombre\":\"  Hilo rojo \",\"descripcion\":\"Carrete\",\"negocioId\":\"%s\",\"costo\":10,\"estado\":\"ACTIVO\"}"
                        .formatted(negocioA)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("BORRADOR"))
                .andExpect(jsonPath("$.nombre").value("Hilo rojo"))
                .andExpect(jsonPath("$.negocioId").value(negocio.toString()))
                .andExpect(jsonPath("$.costo").doesNotExist());
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s' AND estado = 'BORRADOR'"
                .formatted(negocio))).isEqualTo(1);
    }

    // ---------------------------------------------------------------- C23 (abuso) ------------------------------------

    @Test
    void c23_el_dueno_de_un_negocio_no_puede_crear_ni_listar_en_otro_y_no_se_filtra_si_existe() throws Exception {
        crear(bearer(duenoDe(negocioB)), negocioB, "Secreto de B");
        String duenoA = bearer(duenoDe(negocioA));
        UUID inexistente = UUID.randomUUID();

        MvcResult ajeno = crear(duenoA, negocioB, "Colado en B");
        MvcResult fantasma = crear(duenoA, inexistente, "Colado en nada");
        assertThat(ajeno.getResponse().getStatus()).isEqualTo(403);
        assertThat(json.readTree(ajeno.getResponse().getContentAsString()).get("detail").asText())
                .as("el detalle del 403 es siempre el mismo texto fijo, sin datos del negocio")
                .isEqualTo(mx.rutaluvianos.catalogo.domain.error.SinPermiso.MENSAJE);
        assertThat(ajeno.getResponse().getContentAsString()).doesNotContain(negocioB.toString());
        assertThat(parecidas(ajeno, fantasma)).as("crear en negocio ajeno y en uno inexistente deben ser indistinguibles").isTrue();

        MvcResult listaAjena = mvc.perform(get("/v1/negocios/%s/productos".formatted(negocioB)).header("Authorization", duenoA)).andReturn();
        MvcResult listaFantasma = mvc.perform(get("/v1/negocios/%s/productos".formatted(inexistente)).header("Authorization", duenoA)).andReturn();
        assertThat(listaAjena.getResponse().getStatus()).isEqualTo(403);
        assertThat(parecidas(listaAjena, listaFantasma)).isTrue();
        assertThat(listaAjena.getResponse().getContentAsString()).doesNotContain("Secreto de B");

        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE nombre = 'Colado en B'")).isZero();
    }

    private boolean parecidas(MvcResult uno, MvcResult otro) throws Exception {
        JsonNode a = json.readTree(uno.getResponse().getContentAsString());
        JsonNode b = json.readTree(otro.getResponse().getContentAsString());
        return uno.getResponse().getStatus() == otro.getResponse().getStatus()
                && a.get("codigo").equals(b.get("codigo")) && a.get("detail").equals(b.get("detail"))
                && a.get("title").equals(b.get("title")) && a.get("type").equals(b.get("type"))
                && uno.getResponse().getContentType().equals(otro.getResponse().getContentType());
    }

    @Test
    void c23_roles_mal_formados_de_otras_plataformas_o_sin_negocio_no_dan_acceso() throws Exception {
        String[][] intentos = {
                {}, // sin roles
                {"admin"}, {"operador"}, {"soporte"}, {"cobranza"},
                {"dueno"}, {"dueno:"}, {"DUENO:%s".formatted(negocioA)}, {"Dueno:%s".formatted(negocioA)},
                {"dueno: %s".formatted(negocioA)}, {"dueno:%s ".formatted(negocioA)},
                {"dueno:%sx".formatted(negocioA)},
                {"dueno:%s,%s".formatted(negocioB, negocioA)},
                {"dueno:%s".formatted(negocioB)}, {"encargado:%s".formatted(negocioB)}, {"empleado:%s".formatted(negocioB)},
                {"propietario:%s".formatted(negocioA)},
        };
        for (String[] roles : intentos) {
            String autorizacion = bearer(roles);
            assertThat(crear(autorizacion, negocioA, "Intruso").getResponse().getStatus())
                    .as("POST con roles %s", List.of(roles)).isEqualTo(403);
            assertThat(mvc.perform(get("/v1/negocios/%s/productos".formatted(negocioA)).header("Authorization", autorizacion))
                    .andReturn().getResponse().getStatus()).as("GET con roles %s", List.of(roles)).isEqualTo(403);
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE nombre = 'Intruso'")).isZero();
    }

    @Test
    void permisos_por_rol_dueno_y_encargado_escriben_el_empleado_solo_lee() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivo(BASE, "Ferretería");
        assertThat(crear(bearer(duenoDe(negocio)), negocio, "Martillo").getResponse().getStatus()).isEqualTo(201);
        assertThat(crear(bearer("encargado:%s".formatted(negocio)), negocio, "Clavos").getResponse().getStatus()).isEqualTo(201);
        assertThat(crear(bearer("empleado:%s".formatted(negocio)), negocio, "Sierra").getResponse().getStatus()).isEqualTo(403);
        assertThat(nombres(listar(bearer("empleado:%s".formatted(negocio)), negocio))).containsExactlyInAnyOrder("Martillo", "Clavos");
        // Con roles en varios negocios, cada uno solo vale en el suyo.
        String variosRoles = bearer("dueno:%s".formatted(negocio), "empleado:%s".formatted(negocioA));
        assertThat(crear(variosRoles, negocioA, "No debe").getResponse().getStatus()).isEqualTo(403);
        assertThat(crear(variosRoles, negocio, "Si debe").getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void con_rol_en_un_negocio_que_no_existe_es_404_y_no_se_crea_nada() throws Exception {
        UUID fantasma = UUID.randomUUID();
        MvcResult resultado = crear(bearer(duenoDe(fantasma)), fantasma, "Huérfano");
        assertThat(resultado.getResponse().getStatus()).isEqualTo(404);
        assertThat(json.readTree(resultado.getResponse().getContentAsString()).get("codigo").asText()).isEqualTo("NEGOCIO_NO_ENCONTRADO");
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE nombre = 'Huérfano'")).isZero();
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE resultado = 'negado' AND negocio_id = '%s'"
                .formatted(fantasma))).isEqualTo(1);
    }

    @Test
    void el_listado_tiene_tope_configurable() throws Exception {
        String dueno = bearer(duenoDe(negocioC));
        for (int i = 0; i < 5; i++) {
            assertThat(crear(dueno, negocioC, "Producto %d".formatted(i)).getResponse().getStatus()).isEqualTo(201);
        }
        assertThat(listar(dueno, negocioC).get("productos")).hasSize(3);
    }

    @Test
    void peticiones_simultaneas_de_dos_negocios_nunca_se_mezclan_con_el_pool_de_conexiones() throws Exception {
        UUID x = EscenarioDeApi.crearNegocioActivo(BASE, "Concurrente X");
        UUID y = EscenarioDeApi.crearNegocioActivo(BASE, "Concurrente Y");
        crear(bearer(duenoDe(x)), x, "Solo X");
        crear(bearer(duenoDe(y)), y, "Solo Y");
        ExecutorService hilos = Executors.newFixedThreadPool(16);
        try {
            List<Future<Boolean>> tareas = new ArrayList<>();
            for (int i = 0; i < 160; i++) {
                boolean paraX = i % 2 == 0;
                Callable<Boolean> tarea = () -> {
                    UUID negocio = paraX ? x : y;
                    List<String> vistos = nombres(listar(bearer(duenoDe(negocio)), negocio));
                    return vistos.equals(List.of(paraX ? "Solo X" : "Solo Y"));
                };
                tareas.add(hilos.submit(tarea));
            }
            for (Future<Boolean> tarea : tareas) {
                assertThat(tarea.get()).isTrue();
            }
        } finally {
            hilos.shutdownNow();
        }
    }

    // ---------------------------------------------------------------- tokens y formato de errores ---------------------

    @Test
    void sin_token_o_con_token_malo_es_401_con_el_formato_de_identidad() throws Exception {
        Par otro = TokensDePrueba.nuevoPar();
        String ruta = "/v1/negocios/%s/productos".formatted(negocioA);
        UUID usuario = UUID.randomUUID();
        List<String> cabeceras = new ArrayList<>();
        cabeceras.add(null);
        cabeceras.add("Bearer basura");
        cabeceras.add("Basic dXN1YXJpbzpjbGF2ZQ==");
        cabeceras.add("Bearer %s".formatted(TokensDePrueba.firmarConKid(otro, PAR.kid(),
                TokensDePrueba.claimsDeAcceso(usuario, List.of(duenoDe(negocioA))).build())));
        cabeceras.add("Bearer %s".formatted(TokensDePrueba.hs256(PAR.claves().getPublic().getEncoded(), PAR.kid(),
                TokensDePrueba.claimsDeAcceso(usuario, List.of(duenoDe(negocioA))).build())));
        cabeceras.add("Bearer %s".formatted(TokensDePrueba.sinFirma(PAR.kid(),
                TokensDePrueba.claimsDeAcceso(usuario, List.of(duenoDe(negocioA))).build())));
        cabeceras.add("Bearer %s".formatted(TokensDePrueba.acceso(otro, duenoDe(negocioA))));
        cabeceras.add("Bearer %s".formatted(TokensDePrueba.firmar(PAR, c -> c.expirationTime(new java.util.Date(System.currentTimeMillis() - 3_600_000)),
                usuario, duenoDe(negocioA))));
        cabeceras.add("Bearer %s".formatted(TokensDePrueba.firmar(PAR, c -> c.claim("prp", "segundo-paso"), usuario)));
        for (String cabecera : cabeceras) {
            var peticion = get(ruta);
            var peticionPost = post(ruta).contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"x\"}");
            if (cabecera != null) {
                peticion = peticion.header("Authorization", cabecera);
                peticionPost = peticionPost.header("Authorization", cabecera);
            }
            for (var p : List.of(peticion, peticionPost)) {
                MvcResult r = mvc.perform(p).andExpect(status().isUnauthorized()).andReturn();
                assertThat(r.getResponse().getContentType()).startsWith("application/problem+json");
                JsonNode cuerpo = json.readTree(r.getResponse().getContentAsString());
                assertThat(cuerpo.get("codigo").asText()).isEqualTo("SESION_INVALIDA");
                assertThat(cuerpo.get("status").asInt()).isEqualTo(401);
                assertThat(cuerpo.get("traza").asText()).matches("[0-9a-f]{8}").isEqualTo(r.getResponse().getHeader("X-Traza"));
                assertThat(cuerpo.get("type").asText()).isEqualTo("https://rutaluvianos.com/errores/sesion-invalida");
            }
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE nombre = 'x'")).isZero();
    }

    @Test
    void errores_de_negocio_y_del_framework_usan_el_mismo_formato() throws Exception {
        String dueno = bearer(duenoDe(negocioA));
        String ruta = "/v1/negocios/%s/productos".formatted(negocioA);
        mvc.perform(post(ruta).header("Authorization", dueno).contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"  \"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("NOMBRE_INVALIDO"))
                .andExpect(jsonPath("$.traza").exists());
        mvc.perform(post(ruta).header("Authorization", dueno).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("NOMBRE_INVALIDO"));
        mvc.perform(post(ruta).header("Authorization", dueno).contentType(MediaType.APPLICATION_JSON).content("{no es json"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("PETICION_INVALIDA"));
        mvc.perform(post(ruta).header("Authorization", dueno).contentType(MediaType.TEXT_PLAIN).content("hola"))
                .andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.codigo").value("FORMATO_NO_SOPORTADO"));
        mvc.perform(get("/v1/negocios/no-es-uuid/productos").header("Authorization", dueno))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("PETICION_INVALIDA"));
        mvc.perform(get("/v1/no-existe").header("Authorization", dueno))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("RUTA_NO_ENCONTRADA"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(ruta).header("Authorization", dueno))
                .andExpect(status().isMethodNotAllowed()).andExpect(jsonPath("$.codigo").value("METODO_NO_PERMITIDO"));
        mvc.perform(post(ruta).header("Authorization", dueno).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"%s\"}".formatted("x".repeat(201))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("NOMBRE_INVALIDO"));
    }

    @Test
    void la_salud_es_publica_aunque_llegue_un_token_roto_y_no_revela_nada() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ok")).andExpect(jsonPath("$.base").value("ok"));
        mvc.perform(get("/actuator/health").header("Authorization", "Bearer vencido-o-roto")).andExpect(status().isOk());
        mvc.perform(post("/actuator/health")).andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- auditoría (decisión 261) -----------------------

    @Test
    void crear_deja_su_rastro_y_el_rechazo_tambien() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivo(BASE, "Rastros");
        UUID usuario = UUID.randomUUID();
        String autorizacion = "Bearer %s".formatted(TokensDePrueba.acceso(PAR, usuario, duenoDe(negocio)));
        MvcResult creado = mvc.perform(post("/v1/negocios/%s/productos".formatted(negocio))
                .header("Authorization", autorizacion).header("User-Agent", "PruebaDeRastro/1.0")
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Con rastro\"}")).andReturn();
        String productoId = json.readTree(creado.getResponse().getContentAsString()).get("id").asText();

        List<String> filas = EscenarioDeApi.textos(BASE, """
                SELECT concat_ws('|', accion, entidad, entidad_id, negocio_id, usuario_id, permiso_tipo, permiso_ref,
                                 resultado, origen, host(ip), user_agent, datos_despues->>'nombre', datos_despues->>'estado')
                FROM catalogo.auditoria WHERE negocio_id = '%s' AND resultado = 'ok'
                """.formatted(negocio));
        assertThat(filas).containsExactly("CREAR_PRODUCTO_BORRADOR|producto|%s|%s|%s|rol|dueno:%s|ok|web|127.0.0.1|PruebaDeRastro/1.0|Con rastro|BORRADOR"
                .formatted(productoId, negocio, usuario, negocio));

        // Un rechazo (otro negocio) deja su fila `negado`, a nombre de quien lo intentó y sobre el negocio que pidió.
        UUID ajeno = EscenarioDeApi.crearNegocioActivo(BASE, "Ajeno");
        mvc.perform(post("/v1/negocios/%s/productos".formatted(ajeno)).header("Authorization", autorizacion)
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Intento\"}")).andExpect(status().isForbidden());
        assertThat(EscenarioDeApi.textos(BASE, """
                SELECT concat_ws('|', accion, usuario_id, resultado, permiso_tipo, datos_despues->>'motivo')
                FROM catalogo.auditoria WHERE negocio_id = '%s'
                """.formatted(ajeno))).containsExactly("CREAR_PRODUCTO_BORRADOR|%s|negado|SinPermiso".formatted(usuario));
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(ajeno))).isZero();
    }

    // ------------------------------------------- H-01: la auditoria de rechazos no se infla -------------------------

    @Test
    void h01_cien_posts_al_mismo_negocio_ajeno_dejan_una_sola_fila_de_auditoria() throws Exception {
        UUID atacante = UUID.randomUUID();
        String bearer = bearerDe(atacante, duenoDe(negocioA));
        for (int i = 0; i < 100; i++) {
            assertThat(crear(bearer, negocioB, "x").getResponse().getStatus()).isEqualTo(403);
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE usuario_id = '%s'".formatted(atacante)))
                .isEqualTo(1);
    }

    @Test
    void h01_cien_posts_a_negocios_distintos_no_pasan_del_tope_de_filas_por_usuario() throws Exception {
        UUID atacante = UUID.randomUUID();
        String bearer = bearerDe(atacante, duenoDe(negocioA));
        for (int i = 0; i < 100; i++) {
            assertThat(crear(bearer, UUID.randomUUID(), "x").getResponse().getStatus()).isEqualTo(403);
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE usuario_id = '%s'".formatted(atacante)))
                .as("rechazos-por-usuario.maximo = 20 por defecto").isEqualTo(20);
    }

    // ------------------------------------------- H-04: texto de entrada y errores del usuario -----------------------

    private String cuerpoRaw(UUID negocio, String bearer, String cuerpo) throws Exception {
        MvcResult r = mvc.perform(post("/v1/negocios/%s/productos".formatted(negocio)).header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo)).andReturn();
        return "%d|%s".formatted(r.getResponse().getStatus(), r.getResponse().getContentAsString());
    }

    @Test
    void h04_nul_y_caracteres_de_control_en_nombre_o_descripcion_son_400_y_no_ensucian_el_registro() throws Exception {
        ch.qos.logback.classic.Logger raiz = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> captura = new ch.qos.logback.core.read.ListAppender<>();
        captura.start();
        raiz.addAppender(captura);
        try {
            String dueno = bearer(duenoDe(negocioA));
            String[] malos = {
                    "{\"nombre\":\"Tor\\u0000tilla\"}", "{\"nombre\":\"Tor\\u0007tilla\"}", "{\"nombre\":\"\\u001b[31mRojo\"}",
                    "{\"nombre\":\"Tor\\ntilla\"}", "{\"nombre\":\"ok\",\"descripcion\":\"a\\u0000b\"}",
                    "{\"nombre\":\"ok\",\"descripcion\":\"a\\u0008b\"}", "{\"nombre\":\"\\ud800\"}" };
            for (String malo : malos) {
                String r = cuerpoRaw(negocioA, dueno, malo);
                assertThat(r).as(malo).startsWith("400|").contains("NOMBRE_INVALIDO");
            }
            // Otros errores de entrada: cuerpo roto, vacio, tipo equivocado, ruta con id que no es UUID.
            assertThat(cuerpoRaw(negocioA, dueno, "{no es json")).startsWith("400|");
            assertThat(cuerpoRaw(negocioA, dueno, "")).startsWith("400|");
            assertThat(cuerpoRaw(negocioA, dueno, "{\"nombre\":123}")).matches("(400|201)\\|.*");
            assertThat(mvc.perform(get("/v1/negocios/no-es-uuid/productos").header("Authorization", dueno)).andReturn()
                    .getResponse().getStatus()).isEqualTo(400);
            assertThat(captura.list).as("los errores del usuario no vuelcan pila ERROR")
                    .noneMatch(e -> e.getLevel().isGreaterOrEqual(ch.qos.logback.classic.Level.ERROR));
            assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE nombre ~ '[\\x01-\\x1f]'")).isZero();
        } finally {
            raiz.detachAppender(captura);
        }
    }

    @Test
    void h04_la_descripcion_puede_llevar_saltos_de_linea() throws Exception {
        String dueno = bearer(duenoDe(negocioA));
        assertThat(cuerpoRaw(negocioA, dueno, "{\"nombre\":\"Con salto\",\"descripcion\":\"linea 1\\nlinea 2\"}")).startsWith("201|");
    }

    // ------------------------------------------- H-12: defaults de seguridad que estaban vivos ----------------------

    @Test
    void h12_las_respuestas_llevan_nosniff_y_las_trazas_son_distintas_de_8_hex() throws Exception {
        java.util.Set<String> trazas = new java.util.HashSet<>();
        for (int i = 0; i < 20; i++) {
            MvcResult r = mvc.perform(get("/v1/negocios/%s/productos".formatted(negocioA))
                    .header("Authorization", bearer(duenoDe(negocioA)))).andReturn();
            assertThat(r.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
            assertThat(r.getResponse().getHeader("X-Frame-Options")).isNotNull();
            String traza = r.getResponse().getHeader("X-Traza");
            assertThat(traza).matches("[0-9a-f]{8}");
            trazas.add(traza);
        }
        assertThat(trazas.size()).as("la traza es aleatoria, no una constante").isGreaterThan(15);
        MvcResult sinToken = mvc.perform(get("/v1/negocios/%s/productos".formatted(negocioA))).andReturn();
        assertThat(sinToken.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
    }

    @Test
    void h12_el_detalle_del_401_es_fijo_y_no_revela_el_motivo() throws Exception {
        String[] malos = {"Bearer basura", "Bearer %s".formatted(TokensDePrueba.hs256("secreto-secreto-secreto-secreto-12".getBytes(), "k",
                TokensDePrueba.claimsDeAcceso(UUID.randomUUID(), List.of()).build())),
                "Bearer %s".formatted(TokensDePrueba.firmar(PAR, b -> b.expirationTime(new java.util.Date(0)), UUID.randomUUID(), "dueno:x")),
                "Bearer %s".formatted(TokensDePrueba.firmar(PAR, b -> b.issuer("otro-emisor"), UUID.randomUUID()))};
        String detalleEsperado = null;
        for (String malo : malos) {
            MvcResult r = mvc.perform(get("/v1/negocios/%s/productos".formatted(negocioA)).header("Authorization", malo)).andReturn();
            assertThat(r.getResponse().getStatus()).isEqualTo(401);
            JsonNode cuerpo = json.readTree(r.getResponse().getContentAsString());
            if (detalleEsperado == null) {
                detalleEsperado = cuerpo.get("detail").asText();
            }
            assertThat(cuerpo.get("detail").asText()).isEqualTo(detalleEsperado);
            assertThat(r.getResponse().getContentAsString()).doesNotContainIgnoringCase("expired").doesNotContainIgnoringCase("signature")
                    .doesNotContainIgnoringCase("issuer").doesNotContainIgnoringCase("jwt").doesNotContainIgnoringCase("kid")
                    .doesNotContainIgnoringCase("algorithm");
            assertThat(r.getResponse().getHeader("WWW-Authenticate")).as("sin pista del motivo").satisfiesAnyOf(
                    h -> assertThat(h).isNull(), h -> assertThat(h).doesNotContainIgnoringCase("expired").doesNotContainIgnoringCase("signature"));
        }
    }
}
