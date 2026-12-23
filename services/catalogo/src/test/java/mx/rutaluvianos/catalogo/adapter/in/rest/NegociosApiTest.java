package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.JWTClaimsSet;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/**
 * El negocio de punta a punta (docs/87 N1 a N23, N28): token RS256 real por JWKS, PostgreSQL real con la V3 migrada y el
 * rol de la aplicación sin BYPASSRLS. Cada prueba crea sus propias personas y negocios con identificadores nuevos, así
 * que el orden de las pruebas no importa.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class NegociosApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final Par PAR = TokensDePrueba.nuevoPar();

    private static final String NEGOCIOS = "/v1/negocios";
    private static final String ADMIN = "/v1/admin/negocios";
    private static final String PUBLICO = "/v1/catalogo/negocios";

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.jwt.jwks-cache-ttl", () -> "PT1H");
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    // ------------------------------------------------------------------ ayudas

    private static String bearer(Consumer<JWTClaimsSet.Builder> ajuste, UUID usuario, String... roles) {
        return "Bearer %s".formatted(TokensDePrueba.firmar(PAR, ajuste, usuario, roles));
    }

    /** Una persona con cuenta activa (correo y teléfono verificados: {@code est=ACTIVO}). */
    private static String persona(UUID usuario) {
        return bearer(c -> { }, usuario);
    }

    private static String sinVerificar(UUID usuario) {
        return bearer(c -> c.claim("est", "PENDIENTE"), usuario);
    }

    private static String admin(UUID usuario) {
        return bearer(c -> c.claim("amr", List.of("pwd", "mfa", "app")), usuario, "admin");
    }

    private static String admin() {
        return admin(UUID.randomUUID());
    }

    private static String abierta() {
        return EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Abarrotes'").getFirst();
    }

    private static String prohibida() {
        return EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Animales vivos' AND estado_apertura = 'PROHIBIDA'").getFirst();
    }

    /** Una categoría cerrada nueva con nombre propio (la crea un admin por la API). */
    private String cerrada() throws Exception {
        MvcResult r = llamar(post("/v1/admin/categorias"), admin(),
                "{\"nombre\":\"%s\",\"estadoApertura\":\"CERRADA\"}".formatted("Cerrada %s".formatted(UUID.randomUUID().toString().substring(0, 8))));
        return ok(r, 201).get("id").asText();
    }

    private MvcResult llamar(MockHttpServletRequestBuilder peticion, String autorizacion, String cuerpo) throws Exception {
        if (autorizacion != null) {
            peticion.header("Authorization", autorizacion);
        }
        if (cuerpo != null) {
            peticion.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        }
        return mvc.perform(peticion).andReturn();
    }

    private JsonNode cuerpo(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    private JsonNode ok(MvcResult r, int estadoEsperado) throws Exception {
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(estadoEsperado);
        return cuerpo(r);
    }

    private String codigo(MvcResult r, int estadoEsperado) throws Exception {
        return ok(r, estadoEsperado).get("codigo").asText();
    }

    private String texto(Map<String, Object> datos) throws Exception {
        return json.writeValueAsString(datos);
    }

    private static Map<String, Object> datos(Object... paresClaveValor) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < paresClaveValor.length; i += 2) {
            m.put((String) paresClaveValor[i], paresClaveValor[i + 1]);
        }
        return m;
    }

    private static List<Map<String, String>> horario() {
        return List.of(Map.of("dia", "LUNES", "abre", "08:00", "cierra", "20:00"),
                Map.of("dia", "MARTES", "abre", "08:00", "cierra", "20:00"));
    }

    private Map<String, Object> completos(String nombre, String categoria) {
        return datos("nombreComercial", nombre, "descripcion", "Todo para la casa", "telefono", "2321234567",
                "categoriaPrincipalId", categoria, "direccion", "Calle Juárez 12, Centro", "lat", 19.4326, "lng", -99.1332,
                "horario", horario());
    }

    private static String unico(String prefijo) {
        return "%s %s".formatted(prefijo, UUID.randomUUID().toString().substring(0, 8));
    }

    private JsonNode crear(String token, Map<String, Object> datos) throws Exception {
        return ok(llamar(post(NEGOCIOS), token, texto(datos)), 201);
    }

    private JsonNode crearCompleto(UUID dueña) throws Exception {
        return crear(persona(dueña), completos(unico("Abarrotes"), abierta()));
    }

    private JsonNode pedirRevision(UUID dueña, String id) throws Exception {
        return ok(llamar(post("%s/%s/solicitud".formatted(NEGOCIOS, id)), persona(dueña), null), 200);
    }

    private JsonNode aprobar(String id) throws Exception {
        return ok(llamar(post("%s/%s/aprobar".formatted(ADMIN, id)), admin(), null), 200);
    }

    private JsonNode enRevision(UUID dueña) throws Exception {
        JsonNode n = crearCompleto(dueña);
        return pedirRevision(dueña, n.get("id").asText());
    }

    private JsonNode activo(UUID dueña) throws Exception {
        return aprobar(enRevision(dueña).get("id").asText());
    }

    private static String estadoEnBase(String id) {
        return EscenarioDeApi.textos(BASE, "SELECT estado FROM catalogo.negocio WHERE id = '%s'".formatted(id)).getFirst();
    }

    private static long filas(String sql) {
        return EscenarioDeApi.contar(BASE, sql);
    }

    private static long auditoria(String accion, String resultado, String negocioId) {
        return filas("SELECT count(*) FROM catalogo.auditoria WHERE accion = '%s' AND resultado = '%s' AND negocio_id = '%s'"
                .formatted(accion, resultado, negocioId));
    }

    // ------------------------------------------------------------------ N1 a N4

    @Test
    void n1_una_cuenta_verificada_crea_un_borrador_y_queda_como_duena_de_ese_negocio() throws Exception {
        UUID dueña = UUID.randomUUID();
        JsonNode n = crear(persona(dueña), datos("nombreComercial", "Tienda de Rosa"));
        assertThat(n.get("estado").asText()).isEqualTo("BORRADOR");
        assertThat(n.get("version").asLong()).isZero();
        assertThat(n.has("usuarioDuenoId")).as("la persona no ve el id interno del dueno").isFalse();
        assertThat(EscenarioDeApi.textos(BASE, "SELECT usuario_dueno_id::text FROM catalogo.negocio WHERE id = '%s'"
                .formatted(n.get("id").asText()))).containsExactly(dueña.toString());
        assertThat(auditoria("CREAR_NEGOCIO", "ok", n.get("id").asText())).isEqualTo(1);
        JsonNode lista = ok(llamar(get(NEGOCIOS), persona(dueña), null), 200);
        assertThat(lista.get("negocios")).hasSize(1);
        assertThat(lista.get("negocios").path(0).get("id").asText()).isEqualTo(n.get("id").asText());
    }

    @Test
    void n2_una_cuenta_sin_verificar_recibe_403_y_no_se_crea_nada() throws Exception {
        UUID persona = UUID.randomUUID();
        MvcResult r = llamar(post(NEGOCIOS), sinVerificar(persona), texto(datos("nombreComercial", "No debe existir")));
        assertThat(codigo(r, 403)).isEqualTo("CUENTA_NO_VERIFICADA");
        assertThat(filas("SELECT count(*) FROM catalogo.negocio WHERE nombre_comercial = 'No debe existir'")).isZero();
        assertThat(filas("SELECT count(*) FROM catalogo.auditoria WHERE usuario_id = '%s' AND accion = 'CREAR_NEGOCIO' AND resultado = 'negado'"
                .formatted(persona))).isEqualTo(1);
    }

    @Test
    void n2_una_cuenta_con_est_raro_o_sin_est_tampoco_crea() throws Exception {
        List<Consumer<JWTClaimsSet.Builder>> raros = List.of(c -> c.claim("est", null), c -> c.claim("est", "activo"),
                c -> c.claim("est", "SUSPENDIDO"), c -> c.claim("est", List.of("ACTIVO")), c -> c.claim("est", true));
        for (var ajuste : raros) {
            MvcResult r = llamar(post(NEGOCIOS), bearer(ajuste, UUID.randomUUID()), texto(datos("nombreComercial", "Raro")));
            assertThat(r.getResponse().getStatus()).isIn(401, 403);
        }
        assertThat(filas("SELECT count(*) FROM catalogo.negocio WHERE nombre_comercial = 'Raro'")).isZero();
    }

    @Test
    void sin_token_o_con_token_malo_es_401_en_las_rutas_del_dueno() throws Exception {
        assertThat(llamar(post(NEGOCIOS), null, texto(datos("nombreComercial", "X"))).getResponse().getStatus()).isEqualTo(401);
        assertThat(llamar(get(NEGOCIOS), null, null).getResponse().getStatus()).isEqualTo(401);
        assertThat(llamar(put("%s/%s".formatted(NEGOCIOS, UUID.randomUUID())), "Bearer basura", "{}").getResponse().getStatus()).isEqualTo(401);
        assertThat(llamar(get("%s/%s/solicitud".formatted(NEGOCIOS, UUID.randomUUID())), null, null).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void n3_dos_negocios_con_el_mismo_nombre_se_permiten() throws Exception {
        String nombre = unico("Misma tienda");
        crear(persona(UUID.randomUUID()), datos("nombreComercial", nombre));
        crear(persona(UUID.randomUUID()), datos("nombreComercial", nombre));
        crear(persona(UUID.randomUUID()), datos("nombreComercial", nombre.toUpperCase()));
        assertThat(filas("SELECT count(*) FROM catalogo.negocio WHERE nombre_comercial = '%s'".formatted(nombre))).isEqualTo(2);
    }

    @Test
    void n4_nombres_invalidos_son_400_nombre_invalido_sin_pila_y_sin_eco_en_crear_y_editar(CapturedOutput salida) throws Exception {
        UUID dueña = UUID.randomUUID();
        JsonNode existente = crear(persona(dueña), datos("nombreComercial", unico("Valido")));
        String id = existente.get("id").asText();
        List<String> invalidos = List.of("", "   ", "a".repeat(121), "con\u0000nul", "con\u0007control", "cero\u200Bancho",
                "bidi\u202Eoculto", "\uFEFFbom", "salto\nde linea", "tab\taqui");
        for (String nombre : invalidos) {
            MvcResult creando = llamar(post(NEGOCIOS), persona(dueña), texto(datos("nombreComercial", nombre)));
            assertThat(codigo(creando, 400)).as("crear con %s", nombre.length()).isEqualTo("NOMBRE_INVALIDO");
            MvcResult editando = llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("nombreComercial", nombre)));
            assertThat(codigo(editando, 400)).isEqualTo("NOMBRE_INVALIDO");
            assertThat(creando.getResponse().getContentAsString()).doesNotContain("bidi").doesNotContain("control");
        }
        assertThat(filas("SELECT count(*) FROM catalogo.negocio WHERE usuario_dueno_id = '%s'".formatted(dueña))).isEqualTo(1);
        assertThat(salida.getAll()).doesNotContain("\tat mx.rutaluvianos").doesNotContain("NombreDeCatalogoInvalido:");
        MvcResult sinNombre = llamar(post(NEGOCIOS), persona(dueña), "{}");
        assertThat(codigo(sinNombre, 400)).isEqualTo("NOMBRE_INVALIDO");
    }

    // ------------------------------------------------------------------ N5, N6

    @Test
    void n5_la_duena_edita_datos_local_telefono_y_horario_y_queda_auditado_con_antes_y_despues() throws Exception {
        UUID dueña = UUID.randomUUID();
        JsonNode n = crearCompleto(dueña);
        String id = n.get("id").asText();
        JsonNode editado = ok(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos(
                "nombreComercial", "Nombre nuevo", "descripcion", "Otra descripción", "telefono", "+52 232 987 6543",
                "direccion", "Av. Reforma 100", "lat", 19.5, "lng", -99.2,
                "horario", List.of(Map.of("dia", "VIERNES", "abre", "10:00", "cierra", "14:00")),
                "version", n.get("version").asLong()))), 200);
        assertThat(editado.get("nombreComercial").asText()).isEqualTo("Nombre nuevo");
        assertThat(editado.get("telefono").asText()).isEqualTo("+522329876543");
        assertThat(editado.get("direccion").asText()).isEqualTo("Av. Reforma 100");
        assertThat(editado.get("horario")).hasSize(1);
        assertThat(editado.get("version").asLong()).isEqualTo(n.get("version").asLong() + 1);
        assertThat(editado.get("estado").asText()).isEqualTo("BORRADOR");
        List<String> antes = EscenarioDeApi.textos(BASE, "SELECT datos_antes->>'nombre' FROM catalogo.auditoria WHERE accion = 'EDITAR_NEGOCIO' AND negocio_id = '%s'".formatted(id));
        List<String> despues = EscenarioDeApi.textos(BASE, "SELECT datos_despues->>'nombre' FROM catalogo.auditoria WHERE accion = 'EDITAR_NEGOCIO' AND negocio_id = '%s'".formatted(id));
        assertThat(antes).hasSize(1).first().asString().startsWith("Abarrotes");
        assertThat(despues).containsExactly("Nombre nuevo");
        String telefonoAuditado = EscenarioDeApi.textos(BASE, "SELECT datos_despues->>'telefono' FROM catalogo.auditoria WHERE accion = 'EDITAR_NEGOCIO' AND negocio_id = '%s'".formatted(id)).getFirst();
        assertThat(telefonoAuditado).doesNotContain("9876543").endsWith("6543");
    }

    @Test
    void n6_otra_persona_recibe_el_mismo_403_exista_o_no_el_negocio_en_editar_solicitar_y_ver_la_solicitud() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = crearCompleto(dueña).get("id").asText();
        String otra = persona(UUID.randomUUID());
        String inexistente = UUID.randomUUID().toString();
        List<MockHttpServletRequestBuilder[]> pares = List.of(
                new MockHttpServletRequestBuilder[] {put("%s/%s".formatted(NEGOCIOS, id)), put("%s/%s".formatted(NEGOCIOS, inexistente))},
                new MockHttpServletRequestBuilder[] {post("%s/%s/solicitud".formatted(NEGOCIOS, id)), post("%s/%s/solicitud".formatted(NEGOCIOS, inexistente))},
                new MockHttpServletRequestBuilder[] {get("%s/%s/solicitud".formatted(NEGOCIOS, id)), get("%s/%s/solicitud".formatted(NEGOCIOS, inexistente))});
        for (MockHttpServletRequestBuilder[] par : pares) {
            MvcResult ajeno = llamar(par[0], otra, "{\"nombreComercial\":\"Robado\"}");
            MvcResult noExiste = llamar(par[1], otra, "{\"nombreComercial\":\"Robado\"}");
            assertThat(ajeno.getResponse().getStatus()).isEqualTo(403);
            assertThat(noExiste.getResponse().getStatus()).isEqualTo(403);
            JsonNode a = cuerpo(ajeno);
            JsonNode b = cuerpo(noExiste);
            assertThat(a.get("codigo")).isEqualTo(b.get("codigo"));
            assertThat(a.get("detail")).isEqualTo(b.get("detail"));
            assertThat(a.get("title")).isEqualTo(b.get("title"));
            assertThat(ajeno.getResponse().getContentAsString()).doesNotContain(id);
        }
        assertThat(estadoEnBase(id)).isEqualTo("BORRADOR");
        assertThat(EscenarioDeApi.textos(BASE, "SELECT nombre_comercial FROM catalogo.negocio WHERE id = '%s'".formatted(id)).getFirst())
                .startsWith("Abarrotes");
    }

    @Test
    void n6_otra_persona_ni_siquiera_averigua_si_su_cuerpo_era_valido_ni_en_que_estado_esta() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = enRevision(dueña).get("id").asText();
        MvcResult r = llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(UUID.randomUUID()), "{\"nombreComercial\":\"   \"}");
        assertThat(codigo(r, 403)).isEqualTo("SIN_PERMISO");
    }

    @Test
    void decision_1_el_rol_dueno_de_ese_negocio_en_el_token_tambien_es_la_duena() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = crearCompleto(dueña).get("id").asText();
        String conRol = bearer(c -> { }, UUID.randomUUID(), "dueno:%s".formatted(id));
        ok(llamar(put("%s/%s".formatted(NEGOCIOS, id)), conRol, texto(datos("descripcion", "Editado por el rol"))), 200);
        assertThat(ok(llamar(get("%s/%s/solicitud".formatted(NEGOCIOS, id)), conRol, null), 200).get("descripcion").asText())
                .isEqualTo("Editado por el rol");
        String rolDeOtro = bearer(c -> { }, UUID.randomUUID(), "dueno:%s".formatted(UUID.randomUUID()));
        assertThat(llamar(put("%s/%s".formatted(NEGOCIOS, id)), rolDeOtro, "{}").getResponse().getStatus()).isEqualTo(403);
        String encargado = bearer(c -> { }, UUID.randomUUID(), "encargado:%s".formatted(id));
        assertThat(llamar(put("%s/%s".formatted(NEGOCIOS, id)), encargado, "{}").getResponse().getStatus()).isEqualTo(403);
    }

    @Test
    void h01_una_cuenta_sin_verificar_no_edita_ni_pide_revision_de_su_propio_negocio() throws Exception {
        UUID dueña = UUID.randomUUID();
        JsonNode n = crearCompleto(dueña);
        String id = n.get("id").asText();
        List<Consumer<JWTClaimsSet.Builder>> estados = List.of(c -> c.claim("est", "PENDIENTE"), c -> c.claim("est", "SUSPENDIDO"),
                c -> c.claim("est", "BLOQUEADO"), c -> c.claim("est", null));
        for (var ajuste : estados) {
            String token = bearer(ajuste, dueña);
            MvcResult edicion = llamar(put("%s/%s".formatted(NEGOCIOS, id)), token, texto(datos("descripcion", "no debe quedar")));
            assertThat(codigo(edicion, 403)).isEqualTo("CUENTA_NO_VERIFICADA");
            MvcResult solicitud = llamar(post("%s/%s/solicitud".formatted(NEGOCIOS, id)), token, null);
            assertThat(codigo(solicitud, 403)).isEqualTo("CUENTA_NO_VERIFICADA");
        }
        assertThat(estadoEnBase(id)).isEqualTo("BORRADOR");
        assertThat(EscenarioDeApi.textos(BASE, "SELECT coalesce(descripcion, '-') FROM catalogo.negocio WHERE id = '%s'".formatted(id)))
                .containsExactly("Todo para la casa");
        assertThat(auditoria("EDITAR_NEGOCIO", "ok", id)).isZero();
        // Con la cuenta activa, lo mismo sí pasa (la causa del 403 era la cuenta).
        ok(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("descripcion", "ahora si"))), 200);
        pedirRevision(dueña, id);
    }

    @Test
    void h03_el_pin_se_acepta_con_seis_decimales_y_con_mas_es_400() throws Exception {
        UUID dueña = UUID.randomUUID();
        String bueno = "{\"nombreComercial\":\"Pin\",\"direccion\":\"Calle 1\",\"lat\":19.123456,\"lng\":-99.123456}";
        assertThat(llamar(post(NEGOCIOS), persona(dueña), bueno).getResponse().getStatus()).isEqualTo(201);
        String sieteDecimales = "{\"nombreComercial\":\"Pin\",\"direccion\":\"Calle 1\",\"lat\":19.1234567,\"lng\":-99.1}";
        assertThat(llamar(post(NEGOCIOS), persona(dueña), sieteDecimales).getResponse().getStatus()).isEqualTo(400);
        String cuarenta = "{\"nombreComercial\":\"Pin\",\"direccion\":\"Calle 1\",\"lat\":19.%s,\"lng\":-99.1}".formatted("1".repeat(40));
        assertThat(llamar(post(NEGOCIOS), persona(dueña), cuarenta).getResponse().getStatus()).isEqualTo(400);
        assertThat(filas("SELECT count(*) FROM catalogo.negocio WHERE usuario_dueno_id = '%s'".formatted(dueña))).isEqualTo(1);
    }

    // ------------------------------------------------------------------ N7 a N10

    @Test
    void n7_la_solicitud_incompleta_es_400_y_dice_que_falta_sin_cambiar_el_estado() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = crear(persona(dueña), datos("nombreComercial", "Incompleto")).get("id").asText();
        MvcResult r = llamar(post("%s/%s/solicitud".formatted(NEGOCIOS, id)), persona(dueña), null);
        JsonNode cuerpo = ok(r, 400);
        assertThat(cuerpo.get("codigo").asText()).isEqualTo("DATOS_INCOMPLETOS");
        assertThat(cuerpo.get("detail").asText()).contains("categoría", "domicilio con pin", "teléfono", "horario");
        assertThat(estadoEnBase(id)).isEqualTo("BORRADOR");
    }

    @Test
    void n7_a_medida_que_se_completa_la_lista_de_lo_que_falta_se_acorta() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = crear(persona(dueña), datos("nombreComercial", "Por partes", "categoriaPrincipalId", abierta(),
                "telefono", "2321234567")).get("id").asText();
        JsonNode cuerpo = ok(llamar(post("%s/%s/solicitud".formatted(NEGOCIOS, id)), persona(dueña), null), 400);
        assertThat(cuerpo.get("detail").asText()).contains("domicilio con pin", "horario").doesNotContain("teléfono")
                .doesNotContain("categoría");
    }

    @Test
    void n8_una_categoria_cerrada_sin_autorizacion_es_403_y_con_autorizacion_del_admin_se_puede() throws Exception {
        UUID dueña = UUID.randomUUID();
        String cerrada = cerrada();
        MvcResult sin = llamar(post(NEGOCIOS), persona(dueña), texto(completos("Con cerrada", cerrada)));
        assertThat(codigo(sin, 403)).isEqualTo("CATEGORIA_NO_PERMITIDA");
        String id = crearCompleto(dueña).get("id").asText();
        MvcResult cambio = llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("categoriaPrincipalId", cerrada)));
        assertThat(codigo(cambio, 403)).isEqualTo("CATEGORIA_NO_PERMITIDA");
        ok(llamar(post("%s/%s/categorias-autorizadas".formatted(ADMIN, id)), admin(),
                texto(datos("categoriaId", cerrada, "evidencia", "Licencia sanitaria 123"))), 201);
        JsonNode con = ok(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("categoriaPrincipalId", cerrada))), 200);
        assertThat(con.get("categoriaPrincipalId").asText()).isEqualTo(cerrada);
        // La autorización es de ESE negocio: otro negocio con la misma cerrada sigue en 403.
        String otro = crearCompleto(dueña).get("id").asText();
        assertThat(codigo(llamar(put("%s/%s".formatted(NEGOCIOS, otro)), persona(dueña), texto(datos("categoriaPrincipalId", cerrada))), 403))
                .isEqualTo("CATEGORIA_NO_PERMITIDA");
    }

    @Test
    void n8_una_prohibida_es_403_siempre_y_el_admin_no_la_puede_autorizar() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = crearCompleto(dueña).get("id").asText();
        assertThat(codigo(llamar(post(NEGOCIOS), persona(dueña), texto(completos("Con prohibida", prohibida()))), 403))
                .isEqualTo("CATEGORIA_NO_PERMITIDA");
        assertThat(codigo(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("categoriaPrincipalId", prohibida()))), 403))
                .isEqualTo("CATEGORIA_NO_PERMITIDA");
        assertThat(codigo(llamar(post("%s/%s/categorias-autorizadas".formatted(ADMIN, id)), admin(),
                texto(datos("categoriaId", prohibida(), "evidencia", "x"))), 409)).isEqualTo("CATEGORIA_NO_AUTORIZABLE");
        assertThat(codigo(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("categoriaPrincipalId", prohibida()))), 403))
                .isEqualTo("CATEGORIA_NO_PERMITIDA");
        assertThat(filas("SELECT count(*) FROM catalogo.negocio_categoria_autorizada WHERE negocio_id = '%s'".formatted(id))).isZero();
    }

    @Test
    void n8_una_categoria_que_no_existe_da_el_mismo_403_que_una_cerrada() throws Exception {
        UUID dueña = UUID.randomUUID();
        MvcResult noExiste = llamar(post(NEGOCIOS), persona(dueña), texto(completos("X", UUID.randomUUID().toString())));
        MvcResult cerrada = llamar(post(NEGOCIOS), persona(dueña), texto(completos("X", cerrada())));
        assertThat(ok(noExiste, 403).get("detail")).isEqualTo(ok(cerrada, 403).get("detail"));
    }

    @Test
    void n9_un_pin_fuera_de_mexico_o_de_rango_o_absurdo_es_400() throws Exception {
        UUID dueña = UUID.randomUUID();
        for (String[] pin : new String[][] {{"40.7128", "-74.0060"}, {"91", "-99"}, {"19", "181"}, {"0", "0"}, {"19.4", "-118.9"},
                {"1e999999999", "-99"}, {"19", "-1e999999999"}, {"1e-999999999", "-99"}}) {
            String cuerpo = "{\"nombreComercial\":\"Pin\",\"direccion\":\"Calle 1\",\"lat\":%s,\"lng\":%s}".formatted(pin[0], pin[1]);
            MvcResult r = llamar(post(NEGOCIOS), persona(dueña), cuerpo);
            assertThat(r.getResponse().getStatus()).as("%s,%s", pin[0], pin[1]).isEqualTo(400);
        }
        assertThat(filas("SELECT count(*) FROM catalogo.negocio WHERE usuario_dueno_id = '%s'".formatted(dueña))).isZero();
        assertThat(llamar(post(NEGOCIOS), persona(dueña), "{\"nombreComercial\":\"Pin\",\"direccion\":\"Calle 1\"}").getResponse().getStatus())
                .isEqualTo(400);
    }

    @Test
    void n10_un_borrador_completo_pasa_a_revision_y_ya_no_se_edita_hasta_que_el_admin_responda() throws Exception {
        UUID dueña = UUID.randomUUID();
        JsonNode r = enRevision(dueña);
        String id = r.get("id").asText();
        assertThat(r.get("estado").asText()).isEqualTo("EN_REVISION");
        MvcResult edicion = llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("nombreComercial", "Cambio")));
        assertThat(codigo(edicion, 409)).isEqualTo("NEGOCIO_NO_EDITABLE");
        // Puede ver su solicitud y su estado.
        assertThat(ok(llamar(get("%s/%s/solicitud".formatted(NEGOCIOS, id)), persona(dueña), null), 200).get("estado").asText())
                .isEqualTo("EN_REVISION");
        assertThat(auditoria("SOLICITAR_REVISION_DE_NEGOCIO", "ok", id)).isEqualTo(1);
        assertThat(codigo(llamar(post("%s/%s/solicitud".formatted(NEGOCIOS, id)), persona(dueña), null), 409)).isEqualTo("TRANSICION_INVALIDA");
    }

    // ------------------------------------------------------------------ N11 a N17

    @Test
    void n11_el_admin_aprueba_queda_activo_auditado_y_solo_entonces_sale_en_la_ficha_publica() throws Exception {
        UUID dueña = UUID.randomUUID();
        JsonNode r = enRevision(dueña);
        String id = r.get("id").asText();
        assertThat(llamar(get("%s/%s".formatted(PUBLICO, id)), null, null).getResponse().getStatus()).isEqualTo(404);
        JsonNode a = aprobar(id);
        assertThat(a.get("estado").asText()).isEqualTo("ACTIVO");
        assertThat(a.get("usuarioDuenoId").asText()).isEqualTo(dueña.toString());
        assertThat(estadoEnBase(id)).isEqualTo("ACTIVO");
        assertThat(auditoria("APROBAR_NEGOCIO", "ok", id)).isEqualTo(1);
        assertThat(ok(llamar(get("%s/%s".formatted(PUBLICO, id)), null, null), 200).get("id").asText()).isEqualTo(id);
    }

    @Test
    void n12_quien_no_es_admin_recibe_403_en_cada_ruta_de_decision_y_no_cambia_nada() throws Exception {
        UUID dueña = UUID.randomUUID();
        JsonNode r = enRevision(dueña);
        String id = r.get("id").asText();
        List<String> sinAdmin = List.of(persona(dueña), persona(UUID.randomUUID()),
                bearer(c -> { }, UUID.randomUUID(), "cliente"), bearer(c -> { }, UUID.randomUUID(), "dueno:%s".formatted(id)),
                bearer(c -> { }, UUID.randomUUID(), "encargado:%s".formatted(id)),
                bearer(c -> c.claim("amr", List.of("pwd", "mfa", "app")), UUID.randomUUID(), "empleado:%s".formatted(id)));
        for (String token : sinAdmin) {
            for (MockHttpServletRequestBuilder ruta : List.of(post("%s/%s/aprobar".formatted(ADMIN, id)),
                    post("%s/%s/rechazar".formatted(ADMIN, id)), post("%s/%s/suspender".formatted(ADMIN, id)),
                    post("%s/%s/reactivar".formatted(ADMIN, id)), post("%s/%s/categorias-autorizadas".formatted(ADMIN, id)),
                    get(ADMIN))) {
                MvcResult res = llamar(ruta, token, "{\"motivo\":\"x\",\"categoriaId\":\"%s\",\"evidencia\":\"x\"}".formatted(abierta()));
                assertThat(res.getResponse().getStatus()).as(res.getRequest().getRequestURI()).isEqualTo(403);
            }
        }
        assertThat(estadoEnBase(id)).isEqualTo("EN_REVISION");
    }

    @Test
    void n13_un_admin_sin_segundo_paso_o_sin_sesion_activa_nunca_entra() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = enRevision(dueña).get("id").asText();
        List<java.util.function.Supplier<MockHttpServletRequestBuilder>> rutas = List.of(() -> get(ADMIN),
                () -> post("%s/%s/aprobar".formatted(ADMIN, id)), () -> post("%s/%s/rechazar".formatted(ADMIN, id)),
                () -> post("%s/%s/suspender".formatted(ADMIN, id)), () -> post("%s/%s/reactivar".formatted(ADMIN, id)),
                () -> post("%s/%s/categorias-autorizadas".formatted(ADMIN, id)));
        String sinMfa = bearer(c -> c.claim("amr", List.of("pwd")), UUID.randomUUID(), "admin");
        String sinAmr = bearer(c -> { }, UUID.randomUUID(), "admin");
        for (var ruta : rutas) {
            for (String token : List.of(sinMfa, sinAmr)) {
                MvcResult res = llamar(ruta.get(), token, "{\"motivo\":\"x\"}");
                assertThat(res.getResponse().getStatus()).isIn(401, 403);
                assertThat(res.getResponse().getStatus()).isEqualTo(403);
            }
        }
        List<Consumer<JWTClaimsSet.Builder>> sinSesion = List.of(c -> c.claim("est", null), c -> c.claim("est", "PENDIENTE"),
                c -> c.claim("est", "SUSPENDIDO"), c -> c.claim("sid", null), c -> c.claim("sid", "no-es-uuid"));
        for (var ajuste : sinSesion) {
            String token = bearer(c -> {
                c.claim("amr", List.of("pwd", "mfa", "app"));
                ajuste.accept(c);
            }, UUID.randomUUID(), "admin");
            for (var ruta : rutas) {
                MvcResult res = llamar(ruta.get(), token, "{\"motivo\":\"x\"}");
                assertThat(res.getResponse().getStatus()).as("%s %s", res.getRequest().getRequestURI(), res.getResponse().getContentAsString()).isEqualTo(401);
            }
        }
        assertThat(llamar(get(ADMIN), null, null).getResponse().getStatus()).isEqualTo(401);
        assertThat(estadoEnBase(id)).isEqualTo("EN_REVISION");
    }

    @Test
    void n14_rechazar_sin_motivo_es_400_y_con_motivo_vuelve_a_borrador_y_la_duena_lo_ve() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = enRevision(dueña).get("id").asText();
        for (String cuerpo : new String[] {null, "{}", "{\"motivo\":\"\"}", "{\"motivo\":\"   \"}", "{\"motivo\":null}"}) {
            MvcResult res = llamar(post("%s/%s/rechazar".formatted(ADMIN, id)), admin(), cuerpo);
            assertThat(res.getResponse().getStatus()).as(String.valueOf(cuerpo)).isEqualTo(400);
        }
        assertThat(estadoEnBase(id)).isEqualTo("EN_REVISION");
        JsonNode r = ok(llamar(post("%s/%s/rechazar".formatted(ADMIN, id)), admin(), "{\"motivo\":\"La dirección no coincide\"}"), 200);
        assertThat(r.get("estado").asText()).isEqualTo("BORRADOR");
        assertThat(ok(llamar(get("%s/%s/solicitud".formatted(NEGOCIOS, id)), persona(dueña), null), 200).get("motivoRechazo").asText())
                .isEqualTo("La dirección no coincide");
        assertThat(ok(llamar(get(NEGOCIOS), persona(dueña), null), 200).get("negocios").path(0).get("motivoRechazo").asText())
                .isEqualTo("La dirección no coincide");
        assertThat(auditoria("RECHAZAR_NEGOCIO", "ok", id)).isEqualTo(1);
        // Y puede corregir y pedir otra vez.
        ok(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("direccion", "Calle corregida 5", "lat", 19.4, "lng", -99.1))), 200);
        assertThat(pedirRevision(dueña, id).get("motivoRechazo")).isNull();
    }

    @Test
    void n15_suspender_con_motivo_saca_de_la_ficha_y_sin_motivo_es_400() throws Exception {
        String id = activo(UUID.randomUUID()).get("id").asText();
        assertThat(llamar(get("%s/%s".formatted(PUBLICO, id)), null, null).getResponse().getStatus()).isEqualTo(200);
        for (String cuerpo : new String[] {null, "{}", "{\"motivo\":\"  \"}"}) {
            assertThat(llamar(post("%s/%s/suspender".formatted(ADMIN, id)), admin(), cuerpo).getResponse().getStatus()).isEqualTo(400);
        }
        assertThat(estadoEnBase(id)).isEqualTo("ACTIVO");
        JsonNode s = ok(llamar(post("%s/%s/suspender".formatted(ADMIN, id)), admin(), "{\"motivo\":\"Quejas repetidas\"}"), 200);
        assertThat(s.get("estado").asText()).isEqualTo("SUSPENDIDO");
        assertThat(s.get("motivoSuspension").asText()).isEqualTo("Quejas repetidas");
        assertThat(llamar(get("%s/%s".formatted(PUBLICO, id)), null, null).getResponse().getStatus()).isEqualTo(404);
        assertThat(auditoria("SUSPENDER_NEGOCIO", "ok", id)).isEqualTo(1);
    }

    @Test
    void n16_reactivar_un_suspendido_lo_deja_activo_y_otra_vez_en_la_ficha() throws Exception {
        String id = activo(UUID.randomUUID()).get("id").asText();
        ok(llamar(post("%s/%s/suspender".formatted(ADMIN, id)), admin(), "{\"motivo\":\"Quejas\"}"), 200);
        JsonNode r = ok(llamar(post("%s/%s/reactivar".formatted(ADMIN, id)), admin(), null), 200);
        assertThat(r.get("estado").asText()).isEqualTo("ACTIVO");
        assertThat(r.has("motivoSuspension")).isFalse();
        assertThat(llamar(get("%s/%s".formatted(PUBLICO, id)), null, null).getResponse().getStatus()).isEqualTo(200);
        assertThat(auditoria("REACTIVAR_NEGOCIO", "ok", id)).isEqualTo(1);
    }

    @Test
    void n17_las_transiciones_no_permitidas_son_409_y_no_cambian_nada() throws Exception {
        UUID dueña = UUID.randomUUID();
        String borrador = crearCompleto(dueña).get("id").asText();
        assertThat(codigo(llamar(post("%s/%s/aprobar".formatted(ADMIN, borrador)), admin(), null), 409)).isEqualTo("TRANSICION_INVALIDA");
        assertThat(codigo(llamar(post("%s/%s/rechazar".formatted(ADMIN, borrador)), admin(), "{\"motivo\":\"x\"}"), 409)).isEqualTo("TRANSICION_INVALIDA");
        assertThat(codigo(llamar(post("%s/%s/suspender".formatted(ADMIN, borrador)), admin(), "{\"motivo\":\"x\"}"), 409)).isEqualTo("TRANSICION_INVALIDA");
        assertThat(codigo(llamar(post("%s/%s/reactivar".formatted(ADMIN, borrador)), admin(), null), 409)).isEqualTo("TRANSICION_INVALIDA");
        assertThat(estadoEnBase(borrador)).isEqualTo("BORRADOR");
        String activo = activo(UUID.randomUUID()).get("id").asText();
        assertThat(codigo(llamar(post("%s/%s/aprobar".formatted(ADMIN, activo)), admin(), null), 409)).isEqualTo("TRANSICION_INVALIDA");
        assertThat(codigo(llamar(post("%s/%s/reactivar".formatted(ADMIN, activo)), admin(), null), 409)).isEqualTo("TRANSICION_INVALIDA");
        assertThat(codigo(llamar(post("%s/%s/rechazar".formatted(ADMIN, activo)), admin(), "{\"motivo\":\"x\"}"), 409)).isEqualTo("TRANSICION_INVALIDA");
        assertThat(estadoEnBase(activo)).isEqualTo("ACTIVO");
        assertThat(auditoria("APROBAR_NEGOCIO", "negado", borrador)).isEqualTo(1);
    }

    @Test
    void un_negocio_que_no_existe_es_404_para_el_admin() throws Exception {
        MvcResult r = llamar(post("%s/%s/aprobar".formatted(ADMIN, UUID.randomUUID())), admin(), null);
        assertThat(codigo(r, 404)).isEqualTo("NEGOCIO_NO_ENCONTRADO");
    }

    // ------------------------------------------------------------------ N18

    @Test
    void n18_un_activo_que_cambia_domicilio_o_categoria_vuelve_a_revision_y_telefono_u_horario_no() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = activo(dueña).get("id").asText();
        JsonNode soloTelefonoYHorario = ok(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("telefono", "2325550000",
                "horario", List.of(Map.of("dia", "DOMINGO", "abre", "10:00", "cierra", "14:00"))))), 200);
        assertThat(soloTelefonoYHorario.get("estado").asText()).isEqualTo("ACTIVO");
        JsonNode domicilio = ok(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("direccion", "Otra calle 9",
                "lat", 19.5, "lng", -99.2))), 200);
        assertThat(domicilio.get("estado").asText()).isEqualTo("EN_REVISION");
        assertThat(llamar(get("%s/%s".formatted(PUBLICO, id)), null, null).getResponse().getStatus()).isEqualTo(404);
        assertThat(auditoria("DEVOLVER_NEGOCIO_A_REVISION", "ok", id)).isEqualTo(1);
        // Aprobado otra vez, el cambio de categoría también lo devuelve.
        aprobar(id);
        String otraCategoria = EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Hogar'").getFirst();
        JsonNode categoria = ok(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("categoriaPrincipalId", otraCategoria))), 200);
        assertThat(categoria.get("estado").asText()).isEqualTo("EN_REVISION");
    }

    // ------------------------------------------------------------------ N19

    @Test
    void n19_dos_admins_que_aprueban_y_rechazan_a_la_vez_uno_gana_y_el_otro_recibe_409() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            JsonNode enRevision = enRevision(UUID.randomUUID());
            String id = enRevision.get("id").asText();
            long version = enRevision.get("version").asLong();
            ExecutorService hilos = Executors.newFixedThreadPool(2);
            CountDownLatch salida = new CountDownLatch(1);
            try {
                Future<Integer> aprueba = hilos.submit(() -> {
                    salida.await();
                    return llamar(post("%s/%s/aprobar".formatted(ADMIN, id)), admin(), "{\"version\":%d}".formatted(version)).getResponse().getStatus();
                });
                Future<Integer> rechaza = hilos.submit(() -> {
                    salida.await();
                    return llamar(post("%s/%s/rechazar".formatted(ADMIN, id)), admin(), "{\"motivo\":\"No cumple\",\"version\":%d}".formatted(version)).getResponse().getStatus();
                });
                salida.countDown();
                List<Integer> estados = new ArrayList<>(List.of(aprueba.get(), rechaza.get()));
                estados.sort(Integer::compare);
                assertThat(estados).as("vuelta %d", vuelta).containsExactly(200, 409);
            } finally {
                hilos.shutdownNow();
            }
            String estado = estadoEnBase(id);
            assertThat(estado).isIn("ACTIVO", "BORRADOR");
            assertThat(auditoria("APROBAR_NEGOCIO", "ok", id) + auditoria("RECHAZAR_NEGOCIO", "ok", id)).isEqualTo(1);
        }
    }

    @Test
    void n19_una_version_vieja_es_409_y_la_vigente_pasa() throws Exception {
        UUID dueña = UUID.randomUUID();
        JsonNode n = crearCompleto(dueña);
        String id = n.get("id").asText();
        ok(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("descripcion", "v1", "version", 0))), 200);
        MvcResult vieja = llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("descripcion", "v2", "version", 0)));
        assertThat(codigo(vieja, 409)).isEqualTo("VERSION_DESACTUALIZADA");
        ok(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("descripcion", "v2", "version", 1))), 200);
    }

    // ------------------------------------------------------------------ N20

    @Test
    void n20_autorizar_una_cerrada_con_evidencia_la_liga_al_negocio_y_la_audita() throws Exception {
        String id = crearCompleto(UUID.randomUUID()).get("id").asText();
        String cerrada = cerrada();
        UUID adminId = UUID.randomUUID();
        JsonNode a = ok(llamar(post("%s/%s/categorias-autorizadas".formatted(ADMIN, id)), admin(adminId),
                texto(datos("categoriaId", cerrada, "evidencia", "Licencia sanitaria 123"))), 201);
        assertThat(a.get("negocioId").asText()).isEqualTo(id);
        assertThat(a.get("categoriaId").asText()).isEqualTo(cerrada);
        assertThat(a.get("autorizadoPor").asText()).isEqualTo(adminId.toString());
        assertThat(filas("SELECT count(*) FROM catalogo.negocio_categoria_autorizada WHERE negocio_id = '%s' AND categoria_id = '%s' AND evidencia_ref = 'Licencia sanitaria 123'"
                .formatted(id, cerrada))).isEqualTo(1);
        assertThat(filas("SELECT count(*) FROM catalogo.auditoria WHERE accion = 'AUTORIZAR_CATEGORIA_DE_NEGOCIO' AND negocio_id = '%s' AND resultado = 'ok'"
                .formatted(id))).isEqualTo(1);
        assertThat(codigo(llamar(post("%s/%s/categorias-autorizadas".formatted(ADMIN, id)), admin(),
                texto(datos("categoriaId", cerrada, "evidencia", "otra"))), 409)).isEqualTo("CATEGORIA_YA_AUTORIZADA");
    }

    @Test
    void n20_abierta_es_409_sin_evidencia_es_400_y_categoria_inexistente_es_404() throws Exception {
        String id = crearCompleto(UUID.randomUUID()).get("id").asText();
        assertThat(codigo(llamar(post("%s/%s/categorias-autorizadas".formatted(ADMIN, id)), admin(),
                texto(datos("categoriaId", abierta(), "evidencia", "x"))), 409)).isEqualTo("CATEGORIA_NO_AUTORIZABLE");
        String cerrada = cerrada();
        for (String evidencia : new String[] {null, "", "   "}) {
            MvcResult r = llamar(post("%s/%s/categorias-autorizadas".formatted(ADMIN, id)), admin(),
                    texto(datos("categoriaId", cerrada, "evidencia", evidencia)));
            assertThat(r.getResponse().getStatus()).isEqualTo(400);
        }
        assertThat(codigo(llamar(post("%s/%s/categorias-autorizadas".formatted(ADMIN, id)), admin(),
                texto(datos("categoriaId", UUID.randomUUID().toString(), "evidencia", "x"))), 404)).isEqualTo("CATEGORIA_NO_ENCONTRADA");
        assertThat(codigo(llamar(post("%s/%s/categorias-autorizadas".formatted(ADMIN, UUID.randomUUID())), admin(),
                texto(datos("categoriaId", cerrada, "evidencia", "x"))), 404)).isEqualTo("NEGOCIO_NO_ENCONTRADO");
        assertThat(filas("SELECT count(*) FROM catalogo.negocio_categoria_autorizada WHERE negocio_id = '%s'".formatted(id))).isZero();
    }

    // ------------------------------------------------------------------ N21

    @Test
    void n21_la_ficha_publica_solo_trae_lo_publico_sin_telefono_dueno_motivos_ni_estado() throws Exception {
        UUID dueña = UUID.randomUUID();
        JsonNode n = activo(dueña);
        String id = n.get("id").asText();
        MvcResult r = llamar(get("%s/%s".formatted(PUBLICO, id)), null, null);
        JsonNode ficha = ok(r, 200);
        Set<String> campos = new HashSet<>();
        ficha.fieldNames().forEachRemaining(campos::add);
        assertThat(campos).isSubsetOf("id", "nombreComercial", "descripcion", "logoUrl", "categoria", "municipioId");
        assertThat(campos).contains("id", "nombreComercial", "categoria");
        String texto = r.getResponse().getContentAsString();
        assertThat(texto).doesNotContain("2321234567").doesNotContain(dueña.toString()).doesNotContain("telefono")
                .doesNotContain("usuarioDueno").doesNotContain("motivo").doesNotContain("estado").doesNotContain("version")
                .doesNotContain("Calle Juárez").doesNotContain("lat").doesNotContain("horario");
        assertThat(ficha.get("categoria").get("id").asText()).isEqualTo(abierta());
        assertThat(ficha.get("categoria").get("nombre").asText()).isEqualTo("Abarrotes");
    }

    @Test
    void n21_inexistente_borrador_en_revision_y_suspendido_dan_el_mismo_404_idistinguible() throws Exception {
        UUID dueña = UUID.randomUUID();
        String borrador = crearCompleto(dueña).get("id").asText();
        String revision = enRevision(UUID.randomUUID()).get("id").asText();
        String suspendido = activo(UUID.randomUUID()).get("id").asText();
        ok(llamar(post("%s/%s/suspender".formatted(ADMIN, suspendido)), admin(), "{\"motivo\":\"x\"}"), 200);
        MvcResult inexistente = llamar(get("%s/%s".formatted(PUBLICO, UUID.randomUUID())), null, null);
        JsonNode referencia = ok(inexistente, 404);
        for (String id : List.of(borrador, revision, suspendido)) {
            MvcResult r = llamar(get("%s/%s".formatted(PUBLICO, id)), null, null);
            JsonNode c = ok(r, 404);
            assertThat(c.get("codigo")).isEqualTo(referencia.get("codigo"));
            assertThat(c.get("detail")).isEqualTo(referencia.get("detail"));
            assertThat(c.get("title")).isEqualTo(referencia.get("title"));
            assertThat(r.getResponse().getContentAsString().length()).isEqualTo(inexistente.getResponse().getContentAsString().length());
        }
    }

    @Test
    void n21_la_ficha_se_lee_sin_sesion_pero_un_id_que_no_es_uuid_no_revienta() throws Exception {
        assertThat(llamar(get("%s/no-es-uuid".formatted(PUBLICO)), null, null).getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(get("%s/%s".formatted(PUBLICO, UUID.randomUUID())), "Bearer basura", null).getResponse().getStatus()).isIn(401, 404);
    }

    // ------------------------------------------------------------------ N22, N23

    @Test
    void n22_cada_duena_lista_solo_los_suyos_y_la_rls_sigue_forzada() throws Exception {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        String deA1 = crear(persona(a), datos("nombreComercial", unico("De A"))).get("id").asText();
        String deA2 = crear(persona(a), datos("nombreComercial", unico("De A"))).get("id").asText();
        String deB = crear(persona(b), datos("nombreComercial", unico("De B"))).get("id").asText();
        List<String> vistosPorA = ids(ok(llamar(get(NEGOCIOS), persona(a), null), 200));
        List<String> vistosPorB = ids(ok(llamar(get(NEGOCIOS), persona(b), null), 200));
        assertThat(vistosPorA).containsExactlyInAnyOrder(deA1, deA2);
        assertThat(vistosPorB).containsExactly(deB);
        assertThat(ids(ok(llamar(get(NEGOCIOS), persona(UUID.randomUUID()), null), 200))).isEmpty();
        assertThat(EscenarioDeApi.textos(BASE, "SELECT relrowsecurity::text || '/' || relforcerowsecurity::text FROM pg_class WHERE oid = 'catalogo.negocio'::regclass"))
                .containsExactly("true/true");
        // El resumen no trae teléfono ni domicilio.
        assertThat(llamar(get(NEGOCIOS), persona(a), null).getResponse().getContentAsString()).doesNotContain("telefono").doesNotContain("direccion");
    }

    private static List<String> ids(JsonNode lista) {
        List<String> ids = new ArrayList<>();
        lista.get("negocios").forEach(n -> ids.add(n.get("id").asText()));
        return ids;
    }

    @Test
    void n22_un_admin_en_la_lista_de_su_cuenta_no_ve_los_de_las_demas() throws Exception {
        UUID dueña = UUID.randomUUID();
        crear(persona(dueña), datos("nombreComercial", unico("Ajeno")));
        assertThat(ids(ok(llamar(get(NEGOCIOS), admin(), null), 200))).isEmpty();
    }

    @Test
    void n23_un_admin_no_aprueba_rechaza_suspende_reactiva_ni_autoriza_su_propio_negocio() throws Exception {
        UUID adminId = UUID.randomUUID();
        String propio = ok(llamar(post(NEGOCIOS), admin(adminId), texto(completos(unico("Del admin"), abierta()))), 201).get("id").asText();
        ok(llamar(post("%s/%s/solicitud".formatted(NEGOCIOS, propio)), admin(adminId), null), 200);
        for (MvcResult r : List.of(
                llamar(post("%s/%s/aprobar".formatted(ADMIN, propio)), admin(adminId), null),
                llamar(post("%s/%s/rechazar".formatted(ADMIN, propio)), admin(adminId), "{\"motivo\":\"x\"}"),
                llamar(post("%s/%s/suspender".formatted(ADMIN, propio)), admin(adminId), "{\"motivo\":\"x\"}"),
                llamar(post("%s/%s/reactivar".formatted(ADMIN, propio)), admin(adminId), null),
                llamar(post("%s/%s/categorias-autorizadas".formatted(ADMIN, propio)), admin(adminId),
                        texto(datos("categoriaId", cerrada(), "evidencia", "x"))))) {
            assertThat(codigo(r, 403)).isEqualTo("NEGOCIO_PROPIO");
        }
        assertThat(estadoEnBase(propio)).isEqualTo("EN_REVISION");
        // Otro admin sí lo puede aprobar.
        assertThat(aprobar(propio).get("estado").asText()).isEqualTo("ACTIVO");
        // El admin con rol dueno:<id> de ese negocio tampoco decide.
        String ajeno = enRevision(UUID.randomUUID()).get("id").asText();
        String adminConRol = bearer(c -> c.claim("amr", List.of("pwd", "mfa", "app")), UUID.randomUUID(), "admin", "dueno:%s".formatted(ajeno));
        assertThat(codigo(llamar(post("%s/%s/aprobar".formatted(ADMIN, ajeno)), adminConRol, null), 403)).isEqualTo("NEGOCIO_PROPIO");
    }

    @Test
    void el_admin_lista_por_estado_con_el_dueno_y_un_estado_invalido_es_400() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = enRevision(dueña).get("id").asText();
        JsonNode lista = ok(llamar(get(ADMIN + "?estado=EN_REVISION"), admin(), null), 200);
        boolean esta = false;
        for (JsonNode n : lista.get("negocios")) {
            assertThat(n.get("estado").asText()).isEqualTo("EN_REVISION");
            if (n.get("id").asText().equals(id)) {
                esta = true;
                assertThat(n.get("usuarioDuenoId").asText()).isEqualTo(dueña.toString());
            }
        }
        assertThat(esta).isTrue();
        assertThat(llamar(get(ADMIN + "?estado=inventado"), admin(), null).getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(get(ADMIN + "?estado=en_revision"), admin(), null).getResponse().getStatus()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ N28

    @Test
    void n28_el_cuerpo_no_fija_estado_dueno_motivos_id_version_ni_logo() throws Exception {
        UUID dueña = UUID.randomUUID();
        UUID ajena = UUID.randomUUID();
        UUID idImpuesto = UUID.randomUUID();
        String cuerpo = texto(datos("nombreComercial", "Mass assignment", "estado", "ACTIVO", "usuarioDuenoId", ajena.toString(),
                "usuario_dueno_id", ajena.toString(), "motivoRechazo", "impuesto", "motivo_rechazo", "impuesto",
                "motivoSuspension", "impuesto", "id", idImpuesto.toString(), "logoUrl", "https://malo.example/x.png",
                "creadoEn", "2000-01-01T00:00:00Z", "version", 99));
        MvcResult r = llamar(post(NEGOCIOS), persona(dueña), cuerpo);
        JsonNode n = cuerpo(r);
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(201);
        String id = n.get("id").asText();
        assertThat(id).isNotEqualTo(idImpuesto.toString());
        assertThat(n.get("estado").asText()).isEqualTo("BORRADOR");
        assertThat(EscenarioDeApi.textos(BASE, "SELECT usuario_dueno_id::text || '|' || estado || '|' || coalesce(motivo_rechazo, '-') || '|' || coalesce(motivo_suspension, '-') || '|' || coalesce(logo_url, '-') || '|' || version FROM catalogo.negocio WHERE id = '%s'".formatted(id)))
                .containsExactly("%s|BORRADOR|-|-|-|0".formatted(dueña));
        assertThat(filas("SELECT count(*) FROM catalogo.negocio WHERE id = '%s'".formatted(idImpuesto))).isZero();
        // Al editar tampoco.
        ok(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("descripcion", "ok", "estado", "ACTIVO",
                "usuarioDuenoId", ajena.toString(), "motivoRechazo", "x", "id", idImpuesto.toString()))), 200);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT usuario_dueno_id::text || '|' || estado || '|' || coalesce(motivo_rechazo, '-') FROM catalogo.negocio WHERE id = '%s'".formatted(id)))
                .containsExactly("%s|BORRADOR|-".formatted(dueña));
        // Las decisiones del admin tampoco leen un estado del cuerpo.
        String enRevision = enRevision(UUID.randomUUID()).get("id").asText();
        MvcResult decision = llamar(post("%s/%s/rechazar".formatted(ADMIN, enRevision)), admin(),
                "{\"motivo\":\"x\",\"estado\":\"ACTIVO\",\"usuarioDuenoId\":\"%s\"}".formatted(ajena));
        assertThat(ok(decision, 200).get("estado").asText()).isEqualTo("BORRADOR");
    }

    @Test
    void n28_el_estado_solo_cambia_por_las_rutas_de_transicion_nunca_con_put() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = crearCompleto(dueña).get("id").asText();
        for (String estado : new String[] {"EN_REVISION", "ACTIVO", "SUSPENDIDO"}) {
            ok(llamar(put("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), texto(datos("estado", estado, "descripcion", "x"))), 200);
            assertThat(estadoEnBase(id)).isEqualTo("BORRADOR");
        }
    }

    @Test
    void no_hay_delete_ni_ruta_para_borrar_un_negocio() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = crearCompleto(dueña).get("id").asText();
        assertThat(llamar(delete("%s/%s".formatted(NEGOCIOS, id)), persona(dueña), null).getResponse().getStatus()).isEqualTo(405);
        assertThat(llamar(delete("%s/%s".formatted(ADMIN, id)), admin(), null).getResponse().getStatus()).isIn(404, 405);
        assertThat(filas("SELECT count(*) FROM catalogo.negocio WHERE id = '%s'".formatted(id))).isEqualTo(1);
    }

    @Test
    void la_palabra_variante_no_aparece_en_ninguna_respuesta_de_negocios() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = activo(dueña).get("id").asText();
        for (MvcResult r : List.of(llamar(get(NEGOCIOS), persona(dueña), null), llamar(get("%s/%s/solicitud".formatted(NEGOCIOS, id)), persona(dueña), null),
                llamar(get("%s/%s".formatted(PUBLICO, id)), null, null), llamar(get(ADMIN), admin(), null))) {
            assertThat(r.getResponse().getContentAsString().toLowerCase()).doesNotContain("variante");
        }
    }
}
