package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.SessionFactory;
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

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/**
 * Categorías y atributos de punta a punta (docs/86 K1 a K18): token RS256 real por JWKS, PostgreSQL real con la V2
 * migrada y el rol de la aplicación sin BYPASSRLS. Las categorías de arranque no se tocan (cada prueba crea las suyas
 * con nombre propio), así el orden de las pruebas no importa.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class CategoriasApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final Par PAR = TokensDePrueba.nuevoPar();

    private static final String ADMIN = "/v1/admin/categorias";
    private static final String PUBLICO = "/v1/catalogo/categorias";

    /** Los 22 nombres abiertos de la semilla (docs/05 §4 bis): otras pruebas crean categorías, así que no se cuenta el total. */
    private static final List<String> ABIERTAS_DE_LA_SEMILLA = List.of("Alimentos", "Abarrotes", "Frutas y verduras",
            "Carnes y lácteos", "Panadería y tortillería", "Botanas y dulces", "Bebidas sin alcohol", "Comida preparada", "Hogar",
            "Limpieza", "Ferretería", "Cocina y menaje", "Agro", "Insumos agrícolas", "Herramientas", "Cuidado personal", "Mascotas",
            "Ropa y calzado", "Juguetes", "Electrónica y accesorios", "Refacciones", "Papelería");

    private static final Set<String> OCULTAS = Set.of("Medicamentos", "Alcohol", "Tabaco", "Suplementos", "Pirotecnia",
            "Armas y municiones", "Animales vivos", "Dinero y metales preciosos", "Documentos oficiales",
            "Productos falsificados");

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.jwt.jwks-cache-ttl", () -> "PT1H");
        registro.add("spring.jpa.properties.hibernate.generate_statistics", () -> "true");
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    EntityManagerFactory fabrica;

    @Autowired
    javax.sql.DataSource fuenteDeDatos;

    // ------------------------------------------------------------------ ayudas

    private static String unico(String prefijo) {
        return "%s %s".formatted(prefijo, UUID.randomUUID().toString().substring(0, 8));
    }

    private static String bearer(java.util.function.Consumer<com.nimbusds.jwt.JWTClaimsSet.Builder> ajuste, UUID usuario,
            String... roles) {
        return "Bearer %s".formatted(TokensDePrueba.firmar(PAR, ajuste, usuario, roles));
    }

    /** Admin con segundo paso: rol {@code admin} y {@code amr=[pwd, mfa, app]}. */
    private static String admin(UUID usuario) {
        return bearer(c -> c.claim("amr", List.of("pwd", "mfa", "app")), usuario, "admin");
    }

    private static String admin() {
        return admin(UUID.randomUUID());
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

    private JsonNode crearCategoria(String nombre, UUID padre, String estado) throws Exception {
        String cuerpo = "{\"nombre\":%s,\"padreId\":%s,\"estadoApertura\":%s}".formatted(json.writeValueAsString(nombre),
                padre == null ? "null" : "\"%s\"".formatted(padre), estado == null ? "null" : "\"%s\"".formatted(estado));
        return ok(llamar(post(ADMIN), admin(), cuerpo), 201);
    }

    private MvcResult cambiarCategoria(String autorizacion, String id, String nombre, String estado, Long version) throws Exception {
        String cuerpo = "{\"nombre\":%s,\"estadoApertura\":%s,\"version\":%s}".formatted(
                nombre == null ? "null" : json.writeValueAsString(nombre), estado == null ? "null" : "\"%s\"".formatted(estado),
                version);
        return llamar(put("%s/%s".formatted(ADMIN, id)), autorizacion, cuerpo);
    }

    private MvcResult agregarAtributo(String autorizacion, String categoriaId, String nombre, String nivel,
            Boolean obligatorio, Boolean filtro) throws Exception {
        String cuerpo = "{\"nombre\":%s,\"nivel\":%s,\"obligatorio\":%s,\"visibleEnFiltro\":%s}".formatted(
                json.writeValueAsString(nombre), nivel == null ? "null" : "\"%s\"".formatted(nivel), obligatorio, filtro);
        return llamar(post("%s/%s/atributos".formatted(ADMIN, categoriaId)), autorizacion, cuerpo);
    }

    private JsonNode publico() throws Exception {
        return ok(llamar(get(PUBLICO), null, null), 200);
    }

    private static List<String> nombresPublicos(JsonNode arbol) {
        List<String> nombres = new ArrayList<>();
        arbol.get("categorias").forEach(c -> recolectar(c, nombres));
        return nombres;
    }

    private static void recolectar(JsonNode categoria, List<String> nombres) {
        nombres.add(categoria.get("nombre").asText());
        categoria.get("hijas").forEach(h -> recolectar(h, nombres));
    }

    private static JsonNode buscarEnPublico(JsonNode arbol, String nombre) {
        for (JsonNode raiz : arbol.get("categorias")) {
            if (raiz.get("nombre").asText().equals(nombre)) {
                return raiz;
            }
            for (JsonNode hija : raiz.get("hijas")) {
                if (hija.get("nombre").asText().equals(nombre)) {
                    return hija;
                }
            }
        }
        return null;
    }

    private static long filas(String sql) {
        return EscenarioDeApi.contar(BASE, sql);
    }

    // ------------------------------------------------------------------ K1 y K2

    @Test
    void k2_cualquier_persona_sin_sesion_lee_solo_las_abiertas_con_sus_atributos() throws Exception {
        JsonNode arbol = publico();
        List<String> nombres = nombresPublicos(arbol);
        assertThat(nombres).contains("Alimentos", "Abarrotes", "Hogar", "Limpieza", "Juguetes", "Papelería", "Refacciones");
        assertThat(nombres).containsAll(ABIERTAS_DE_LA_SEMILLA);
        assertThat(ABIERTAS_DE_LA_SEMILLA).hasSize(22);
        for (String oculta : OCULTAS) {
            assertThat(nombres).as(oculta).doesNotContain(oculta);
        }
        // Ni el nombre suelto aparece en ninguna parte de la respuesta.
        String texto = arbol.toString();
        assertThat(texto).doesNotContain("Medicamentos").doesNotContain("Pirotecnia").doesNotContain("Armas")
                .doesNotContain("\"Alcohol\"").doesNotContain("CERRADA").doesNotContain("PROHIBIDA");
    }

    @Test
    void k2_una_cerrada_que_se_abre_aparece_y_al_cerrarse_desaparece_con_sus_hijas() throws Exception {
        String padreNombre = unico("Licores");
        String hijaNombre = unico("Tequilas");
        JsonNode padre = crearCategoria(padreNombre, null, "CERRADA");
        JsonNode hija = crearCategoria(hijaNombre, UUID.fromString(padre.get("id").asText()), "ABIERTA");
        assertThat(nombresPublicos(publico())).doesNotContain(padreNombre, hijaNombre);

        JsonNode abierta = ok(cambiarCategoria(admin(), padre.get("id").asText(), null, "ABIERTA", padre.get("version").asLong()), 200);
        assertThat(nombresPublicos(publico())).contains(padreNombre, hijaNombre);

        ok(cambiarCategoria(admin(), padre.get("id").asText(), null, "CERRADA", abierta.get("version").asLong()), 200);
        assertThat(nombresPublicos(publico())).as("cerrar el padre esconde tambien a su hija abierta")
                .doesNotContain(padreNombre, hijaNombre);
        assertThat(hija.get("estadoApertura").asText()).isEqualTo("ABIERTA");
    }

    @Test
    void k3_el_arbol_publico_tiene_maximo_dos_niveles() throws Exception {
        for (JsonNode raiz : publico().get("categorias")) {
            for (JsonNode hija : raiz.get("hijas")) {
                assertThat(hija.get("hijas")).as(hija.get("nombre").asText()).isEmpty();
            }
        }
    }

    @Test
    void k1_el_admin_ve_el_arbol_completo_de_arranque_con_cerradas_y_prohibidas() throws Exception {
        JsonNode arbol = ok(llamar(get(ADMIN), admin(), null), 200);
        List<String> nombres = new ArrayList<>();
        List<String> estados = new ArrayList<>();
        arbol.get("categorias").forEach(c -> {
            nombres.add(c.get("nombre").asText());
            estados.add("%s|%s".formatted(c.get("nombre").asText(), c.get("estadoApertura").asText()));
        });
        assertThat(nombres).contains("Medicamentos", "Alcohol", "Tabaco", "Suplementos", "Pirotecnia", "Armas y municiones",
                "Animales vivos", "Dinero y metales preciosos", "Documentos oficiales", "Productos falsificados");
        assertThat(estados).contains("Medicamentos|CERRADA", "Alcohol|CERRADA", "Tabaco|CERRADA", "Suplementos|CERRADA",
                "Pirotecnia|PROHIBIDA", "Productos falsificados|PROHIBIDA", "Alimentos|ABIERTA");
    }

    // ------------------------------------------------------------------ K4

    @Test
    void k4_un_admin_con_segundo_paso_crea_una_categoria_y_queda_auditada() throws Exception {
        UUID adminId = UUID.randomUUID();
        String nombre = unico("Jardinería");
        MvcResult r = llamar(post(ADMIN), admin(adminId), "{\"nombre\":\"%s\",\"estadoApertura\":\"ABIERTA\"}".formatted(nombre));
        JsonNode creada = ok(r, 201);
        assertThat(creada.get("nombre").asText()).isEqualTo(nombre);
        assertThat(creada.get("estadoApertura").asText()).isEqualTo("ABIERTA");
        assertThat(creada.get("padreId").isNull()).isTrue();
        assertThat(creada.get("version").asLong()).isZero();

        String id = creada.get("id").asText();
        assertThat(filas("SELECT count(*) FROM catalogo.categoria WHERE id = '%s' AND nombre = '%s'".formatted(id, nombre))).isEqualTo(1);
        assertThat(filas("""
                SELECT count(*) FROM catalogo.auditoria WHERE accion = 'CREAR_CATEGORIA' AND entidad = 'categoria'
                  AND entidad_id = '%s' AND usuario_id = '%s' AND resultado = 'ok' AND negocio_id IS NULL
                  AND permiso_tipo = 'rol' AND permiso_ref = 'admin' AND datos_antes IS NULL
                  AND datos_despues->>'nombre' = '%s' AND datos_despues->>'estadoApertura' = 'ABIERTA'
                """.formatted(id, adminId, nombre))).as("una fila de auditoria con el despues").isEqualTo(1);
        assertThat(nombresPublicos(publico())).contains(nombre);
    }

    @Test
    void sin_estado_la_categoria_nace_cerrada_y_no_sale_al_publico() throws Exception {
        String nombre = unico("Pendiente");
        JsonNode creada = ok(llamar(post(ADMIN), admin(), "{\"nombre\":\"%s\"}".formatted(nombre)), 201);
        assertThat(creada.get("estadoApertura").asText()).isEqualTo("CERRADA");
        assertThat(nombresPublicos(publico())).doesNotContain(nombre);
    }

    @Test
    void k4_el_nombre_no_se_repite_bajo_el_mismo_padre_sin_acentos_ni_mayusculas_pero_si_en_otro() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        JsonNode padre = crearCategoria("Cocina %s".formatted(sufijo), null, "ABIERTA");
        UUID padreId = UUID.fromString(padre.get("id").asText());
        crearCategoria("Panadería %s".formatted(sufijo), padreId, "ABIERTA");
        long antes = filas("SELECT count(*) FROM catalogo.categoria");
        for (String repetido : List.of("Panadería %s", "panaderia %s", "PANADERÍA %s", "  Panaderia   %s ")) {
            JsonNode problema = ok(llamar(post(ADMIN), admin(), "{\"nombre\":\"%s\",\"padreId\":\"%s\"}"
                    .formatted(repetido.formatted(sufijo), padreId)), 409);
            assertThat(problema.get("codigo").asText()).isEqualTo("NOMBRE_REPETIDO");
        }
        assertThat(filas("SELECT count(*) FROM catalogo.categoria")).isEqualTo(antes);
        // El mismo nombre en otro padre y en el nivel 1 si se permite.
        JsonNode otroPadre = crearCategoria("Comedor %s".formatted(sufijo), null, "ABIERTA");
        crearCategoria("Panadería %s".formatted(sufijo), UUID.fromString(otroPadre.get("id").asText()), "ABIERTA");
        crearCategoria("Panadería %s".formatted(sufijo), null, "ABIERTA");
    }

    @Test
    void k3_no_se_crea_un_tercer_nivel_ni_una_hija_de_una_prohibida_ni_bajo_un_padre_que_no_existe() throws Exception {
        JsonNode raiz = crearCategoria(unico("Raiz"), null, "ABIERTA");
        JsonNode hija = crearCategoria(unico("Hija"), UUID.fromString(raiz.get("id").asText()), "ABIERTA");
        long antes = filas("SELECT count(*) FROM catalogo.categoria");
        JsonNode profunda = ok(llamar(post(ADMIN), admin(), "{\"nombre\":\"%s\",\"padreId\":\"%s\"}"
                .formatted(unico("Nieta"), hija.get("id").asText())), 409);
        assertThat(profunda.get("codigo").asText()).isEqualTo("ARBOL_DE_DOS_NIVELES");
        String armas = EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Armas y municiones'").getFirst();
        assertThat(ok(llamar(post(ADMIN), admin(), "{\"nombre\":\"%s\",\"padreId\":\"%s\"}".formatted(unico("Cuchillos"), armas)), 409)
                .get("codigo").asText()).isEqualTo("CATEGORIA_PROHIBIDA");
        assertThat(ok(llamar(post(ADMIN), admin(), "{\"nombre\":\"%s\",\"padreId\":\"%s\"}".formatted(unico("Huerfana"), UUID.randomUUID())), 404)
                .get("codigo").asText()).isEqualTo("CATEGORIA_NO_ENCONTRADA");
        assertThat(filas("SELECT count(*) FROM catalogo.categoria")).isEqualTo(antes);
    }

    // ------------------------------------------------------------------ K5 y K6

    private List<MockHttpServletRequestBuilder> todasLasRutasDeAdmin(String categoriaId, String atributoId) {
        return List.of(get(ADMIN), get("%s/%s".formatted(ADMIN, categoriaId)),
                post(ADMIN).contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Intruso\"}"),
                put("%s/%s".formatted(ADMIN, categoriaId)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estadoApertura\":\"ABIERTA\",\"version\":0}"),
                post("%s/%s/atributos".formatted(ADMIN, categoriaId)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Intruso\",\"nivel\":\"PRODUCTO\"}"),
                put("%s/%s/atributos/%s".formatted(ADMIN, categoriaId, atributoId)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"obligatorio\":true,\"version\":0}"));
    }

    @Test
    void k5_quien_no_es_admin_recibe_403_en_todas_las_rutas_de_administracion_aunque_traiga_el_segundo_paso() throws Exception {
        JsonNode categoria = crearCategoria(unico("Protegida"), null, "ABIERTA");
        String id = categoria.get("id").asText();
        JsonNode atributo = ok(agregarAtributo(admin(), id, "Marca", "PRODUCTO", false, false), 201);
        String negocio = UUID.randomUUID().toString();
        long categoriasAntes = filas("SELECT count(*) FROM catalogo.categoria");
        long auditoriaAntes = filas("SELECT count(*) FROM catalogo.auditoria");
        List<List<String>> roles = List.of(List.of("dueno:" + negocio), List.of("encargado:" + negocio),
                List.of("empleado:" + negocio), List.of("cliente"), List.of("repartidor"), List.of("operador"),
                List.of("soporte"), List.of("cobranza"), List.of(), List.of("ADMIN"), List.of("Admin"),
                List.of("admin:" + negocio), List.of("administrador"), List.of("admin "), List.of(" admin"),
                List.of("dueno:" + negocio, "operador"));
        for (List<String> rolesDelToken : roles) {
            // Con la marca del segundo paso: el rol es lo unico que falla.
            String token = bearer(c -> c.claim("amr", List.of("pwd", "mfa", "app")), UUID.randomUUID(), rolesDelToken.toArray(String[]::new));
            for (MockHttpServletRequestBuilder ruta : todasLasRutasDeAdmin(id, atributo.get("id").asText())) {
                MvcResult r = mvc.perform(ruta.header("Authorization", token)).andReturn();
                assertThat(r.getResponse().getStatus()).as("%s %s", rolesDelToken, r.getRequest().getRequestURI()).isEqualTo(403);
                assertThat(cuerpo(r).get("codigo").asText()).as("%s", rolesDelToken).isEqualTo("ACCESO_DENEGADO");
            }
        }
        // El claim de roles como texto (no lista) ni siquiera es un acceso valido: 401, aunque diga exactamente «admin».
        String comoTexto = bearer(c -> c.claim("amr", List.of("pwd", "mfa")).claim("rol", "admin"), UUID.randomUUID());
        assertThat(mvc.perform(get(ADMIN).header("Authorization", comoTexto)).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(filas("SELECT count(*) FROM catalogo.categoria")).isEqualTo(categoriasAntes);
        assertThat(filas("SELECT count(*) FROM catalogo.auditoria")).isEqualTo(auditoriaAntes);
    }

    @Test
    void k6_un_admin_sin_segundo_paso_no_entra_en_ninguna_ruta_ni_con_marcas_mal_formadas() throws Exception {
        JsonNode categoria = crearCategoria(unico("Protegida"), null, "ABIERTA");
        String id = categoria.get("id").asText();
        JsonNode atributo = ok(agregarAtributo(admin(), id, "Marca", "PRODUCTO", false, false), 201);
        long categoriasAntes = filas("SELECT count(*) FROM catalogo.categoria");
        long auditoriaAntes = filas("SELECT count(*) FROM catalogo.auditoria");
        List<java.util.function.Consumer<com.nimbusds.jwt.JWTClaimsSet.Builder>> sinSegundoPaso = List.of(
                c -> { },
                c -> c.claim("amr", List.of()),
                c -> c.claim("amr", List.of("pwd")),
                c -> c.claim("amr", List.of("MFA")),
                c -> c.claim("amr", List.of("mfa ")),
                c -> c.claim("amr", List.of("otp", "sms")),
                c -> c.claim("amr", "mfa"),
                c -> c.claim("amr", "pwd,mfa"),
                c -> c.claim("amr", java.util.Map.of("mfa", true)),
                c -> c.claim("mfa", true),
                c -> c.claim("acr", "mfa"));
        int caso = 0;
        for (var ajuste : sinSegundoPaso) {
            String token = bearer(c -> {
                c.claim("rol", List.of("admin"));
                ajuste.accept(c);
            }, UUID.randomUUID());
            for (MockHttpServletRequestBuilder ruta : todasLasRutasDeAdmin(id, atributo.get("id").asText())) {
                MvcResult r = mvc.perform(ruta.header("Authorization", token)).andReturn();
                assertThat(r.getResponse().getStatus()).as("caso %d %s", caso, r.getRequest().getRequestURI()).isEqualTo(403);
                assertThat(cuerpo(r).get("codigo").asText()).as("caso %d", caso).isEqualTo("SEGUNDO_PASO_REQUERIDO");
            }
            caso++;
        }
        assertThat(filas("SELECT count(*) FROM catalogo.categoria")).isEqualTo(categoriasAntes);
        assertThat(filas("SELECT count(*) FROM catalogo.auditoria")).isEqualTo(auditoriaAntes);
    }

    @Test
    void k6_sin_token_o_con_token_malo_es_401_en_las_rutas_de_administracion() throws Exception {
        for (MockHttpServletRequestBuilder ruta : todasLasRutasDeAdmin(UUID.randomUUID().toString(), UUID.randomUUID().toString())) {
            assertThat(mvc.perform(ruta).andReturn().getResponse().getStatus()).isEqualTo(401);
        }
        for (MockHttpServletRequestBuilder ruta : todasLasRutasDeAdmin(UUID.randomUUID().toString(), UUID.randomUUID().toString())) {
            assertThat(mvc.perform(ruta.header("Authorization", "Bearer basura")).andReturn().getResponse().getStatus()).isEqualTo(401);
        }
    }

    @Test
    void un_admin_con_el_segundo_paso_en_cualquiera_de_sus_formas_validas_entra() throws Exception {
        for (List<String> amr : List.of(List.of("pwd", "mfa", "app"), List.of("pwd", "mfa", "correo"), List.of("mfa"),
                List.of("pwd", "mfa", "recuperacion"))) {
            String token = bearer(c -> c.claim("amr", amr), UUID.randomUUID(), "admin");
            assertThat(mvc.perform(get(ADMIN).header("Authorization", token)).andReturn().getResponse().getStatus())
                    .as("%s", amr).isEqualTo(200);
        }
    }

    // ------------------------------------------------------------------ K7, K8, K9

    @Test
    void k7_una_prohibida_nunca_cambia_el_intento_da_409_no_cambia_nada_y_queda_anotado() throws Exception {
        String id = EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Pirotecnia'").getFirst();
        UUID adminId = UUID.randomUUID();
        for (String estado : List.of("ABIERTA", "CERRADA", "PROHIBIDA")) {
            MvcResult r = cambiarCategoria(admin(adminId), id, null, estado, 0L);
            assertThat(r.getResponse().getStatus()).as(estado).isEqualTo(409);
            assertThat(cuerpo(r).get("codigo").asText()).as(estado).isEqualTo("CATEGORIA_PROHIBIDA");
        }
        assertThat(cambiarCategoria(admin(adminId), id, "Fuegos artificiales", null, 0L).getResponse().getStatus()).isEqualTo(409);
        assertThat(agregarAtributo(admin(adminId), id, "Calibre", "PRODUCTO", false, false).getResponse().getStatus()).isEqualTo(409);
        assertThat(filas("SELECT count(*) FROM catalogo.categoria WHERE id = '%s' AND estado_apertura = 'PROHIBIDA' AND version = 0 AND nombre = 'Pirotecnia'".formatted(id)))
                .isEqualTo(1);
        assertThat(filas("SELECT count(*) FROM catalogo.atributo_categoria WHERE categoria_id = '%s'".formatted(id))).isZero();
        assertThat(nombresPublicos(publico())).doesNotContain("Pirotecnia", "Fuegos artificiales");
        // El intento de abrirla deja rastro (un mismo rechazo se anota una vez por ventana).
        assertThat(filas("""
                SELECT count(*) FROM catalogo.auditoria WHERE accion = 'CAMBIAR_CATEGORIA' AND resultado = 'negado'
                  AND usuario_id = '%s' AND entidad_id = '%s'
                """.formatted(adminId, id))).isEqualTo(1);
    }

    @Test
    void una_existente_no_pasa_a_prohibida_sino_se_cierra() throws Exception {
        JsonNode categoria = crearCategoria(unico("Fuegos"), null, "ABIERTA");
        MvcResult r = cambiarCategoria(admin(), categoria.get("id").asText(), null, "PROHIBIDA", 0L);
        assertThat(r.getResponse().getStatus()).isEqualTo(409);
        assertThat(cuerpo(r).get("codigo").asText()).isEqualTo("APERTURA_NO_PERMITIDA");
        assertThat(filas("SELECT count(*) FROM catalogo.categoria WHERE id = '%s' AND estado_apertura = 'ABIERTA' AND version = 0"
                .formatted(categoria.get("id").asText()))).isEqualTo(1);
    }

    @Test
    void k8_abrir_una_cerrada_se_permite_y_queda_auditado_con_el_antes_y_el_despues() throws Exception {
        UUID adminId = UUID.randomUUID();
        JsonNode cerrada = crearCategoria(unico("Vinos"), null, "CERRADA");
        String id = cerrada.get("id").asText();
        JsonNode abierta = ok(cambiarCategoria(admin(adminId), id, null, "ABIERTA", cerrada.get("version").asLong()), 200);
        assertThat(abierta.get("estadoApertura").asText()).isEqualTo("ABIERTA");
        assertThat(abierta.get("version").asLong()).isEqualTo(1);
        assertThat(filas("""
                SELECT count(*) FROM catalogo.auditoria WHERE accion = 'CAMBIAR_CATEGORIA' AND resultado = 'ok'
                  AND entidad_id = '%s' AND usuario_id = '%s'
                  AND datos_antes->>'estadoApertura' = 'CERRADA' AND datos_despues->>'estadoApertura' = 'ABIERTA'
                  AND (datos_antes->>'version')::int = 0 AND (datos_despues->>'version')::int = 1
                """.formatted(id, adminId))).isEqualTo(1);
        assertThat(nombresPublicos(publico())).contains(cerrada.get("nombre").asText());
    }

    @Test
    void k9_cerrar_una_abierta_solo_cambia_el_estado_y_no_toca_productos() throws Exception {
        long productos = filas("SELECT count(*) FROM catalogo.producto");
        JsonNode abierta = crearCategoria(unico("Dulces"), null, "ABIERTA");
        JsonNode cerrada = ok(cambiarCategoria(admin(), abierta.get("id").asText(), null, "CERRADA", abierta.get("version").asLong()), 200);
        assertThat(cerrada.get("estadoApertura").asText()).isEqualTo("CERRADA");
        assertThat(cerrada.get("nombre").asText()).isEqualTo(abierta.get("nombre").asText());
        assertThat(nombresPublicos(publico())).doesNotContain(abierta.get("nombre").asText());
        assertThat(filas("SELECT count(*) FROM catalogo.producto")).isEqualTo(productos);
    }

    @Test
    void renombrar_respeta_la_unicidad_y_una_categoria_inexistente_es_404() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        JsonNode a = crearCategoria("Aaa %s".formatted(sufijo), null, "ABIERTA");
        crearCategoria("Bbb %s".formatted(sufijo), null, "ABIERTA");
        MvcResult choque = cambiarCategoria(admin(), a.get("id").asText(), "bbb %s".formatted(sufijo), null, 0L);
        assertThat(choque.getResponse().getStatus()).isEqualTo(409);
        assertThat(cuerpo(choque).get("codigo").asText()).isEqualTo("NOMBRE_REPETIDO");
        JsonNode renombrada = ok(cambiarCategoria(admin(), a.get("id").asText(), "Ccc %s".formatted(sufijo), null, 0L), 200);
        assertThat(renombrada.get("nombre").asText()).isEqualTo("Ccc %s".formatted(sufijo));
        assertThat(cambiarCategoria(admin(), UUID.randomUUID().toString(), "X", null, 0L).getResponse().getStatus()).isEqualTo(404);
    }

    // ------------------------------------------------------------------ K10, K11, K12

    @Test
    void k10_el_admin_agrega_un_atributo_con_nivel_obligatorio_y_filtro_y_queda_auditado() throws Exception {
        UUID adminId = UUID.randomUUID();
        JsonNode categoria = crearCategoria(unico("Calzado"), null, "ABIERTA");
        String id = categoria.get("id").asText();
        JsonNode talla = ok(agregarAtributo(admin(adminId), id, "Talla", "ARTICULO", true, true), 201);
        assertThat(talla.get("nombre").asText()).isEqualTo("Talla");
        assertThat(talla.get("nivel").asText()).isEqualTo("ARTICULO");
        assertThat(talla.get("obligatorio").asBoolean()).isTrue();
        assertThat(talla.get("visibleEnFiltro").asBoolean()).isTrue();
        assertThat(talla.get("categoriaId").asText()).isEqualTo(id);
        JsonNode marca = ok(agregarAtributo(admin(adminId), id, "Marca", "PRODUCTO", null, null), 201);
        assertThat(marca.get("obligatorio").asBoolean()).isFalse();
        assertThat(marca.get("visibleEnFiltro").asBoolean()).isFalse();

        assertThat(filas("""
                SELECT count(*) FROM catalogo.atributo_categoria
                WHERE categoria_id = '%s' AND ((nombre = 'Talla' AND nivel = 'ARTICULO' AND obligatorio AND visible_en_filtro)
                   OR (nombre = 'Marca' AND nivel = 'PRODUCTO' AND NOT obligatorio AND NOT visible_en_filtro))
                """.formatted(id))).isEqualTo(2);
        assertThat(filas("""
                SELECT count(*) FROM catalogo.auditoria WHERE accion = 'AGREGAR_ATRIBUTO_CATEGORIA' AND resultado = 'ok'
                  AND usuario_id = '%s' AND entidad = 'atributo_categoria' AND entidad_id = '%s'
                  AND datos_despues->>'nivel' = 'ARTICULO' AND datos_despues->>'categoriaId' = '%s'
                """.formatted(adminId, talla.get("id").asText(), id))).isEqualTo(1);
        JsonNode publica = buscarEnPublico(publico(), categoria.get("nombre").asText());
        assertThat(publica).isNotNull();
        assertThat(publica.get("atributos")).hasSize(2);
    }

    @Test
    void k10_nombre_de_atributo_unico_por_categoria_sin_acentos_ni_mayusculas_nivel_obligatorio_y_categoria_existente() throws Exception {
        JsonNode a = crearCategoria(unico("Aparatos"), null, "ABIERTA");
        JsonNode b = crearCategoria(unico("Bolsas"), null, "ABIERTA");
        ok(agregarAtributo(admin(), a.get("id").asText(), "Garantía", "PRODUCTO", false, false), 201);
        long antes = filas("SELECT count(*) FROM catalogo.atributo_categoria");
        for (String repetido : List.of("Garantía", "garantia", "GARANTÍA", " garantia  ")) {
            MvcResult r = agregarAtributo(admin(), a.get("id").asText(), repetido, "ARTICULO", false, false);
            assertThat(r.getResponse().getStatus()).as(repetido).isEqualTo(409);
            assertThat(cuerpo(r).get("codigo").asText()).isEqualTo("NOMBRE_REPETIDO");
        }
        assertThat(filas("SELECT count(*) FROM catalogo.atributo_categoria")).isEqualTo(antes);
        // En otra categoria si.
        ok(agregarAtributo(admin(), b.get("id").asText(), "Garantía", "PRODUCTO", false, false), 201);
        // Sin nivel o con un nivel que no existe: 400.
        assertThat(agregarAtributo(admin(), a.get("id").asText(), "Peso", null, false, false).getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(post("%s/%s/atributos".formatted(ADMIN, a.get("id").asText())), admin(),
                "{\"nombre\":\"Peso\",\"nivel\":\"INVENTADO\"}").getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(post("%s/%s/atributos".formatted(ADMIN, a.get("id").asText())), admin(),
                "{\"nombre\":\"Peso\",\"nivel\":\"producto\"}").getResponse().getStatus()).isEqualTo(400);
        // Categoria que no existe: 404.
        assertThat(agregarAtributo(admin(), UUID.randomUUID().toString(), "Peso", "PRODUCTO", false, false).getResponse().getStatus())
                .isEqualTo(404);
        // El mismo nombre que ya tiene el padre o una hija tampoco se permite (las hijas heredan).
        JsonNode hija = crearCategoria(unico("Mochilas"), UUID.fromString(a.get("id").asText()), "ABIERTA");
        assertThat(agregarAtributo(admin(), hija.get("id").asText(), "garantia", "PRODUCTO", false, false).getResponse().getStatus())
                .as("la hija repite uno del padre").isEqualTo(409);
        ok(agregarAtributo(admin(), hija.get("id").asText(), "Capacidad", "PRODUCTO", false, false), 201);
        assertThat(agregarAtributo(admin(), a.get("id").asText(), "CAPACIDAD", "PRODUCTO", false, false).getResponse().getStatus())
                .as("el padre repite uno de su hija").isEqualTo(409);
    }

    private static final List<String> NOMBRES_MALOS = List.of("", "   ", "\\u0000", "a\\u0000b", "\\u0007", "a\\tb", "a\\nb",
            "\\u007f", "a\\u200bb", "a\\u202eb", "\\ud800", "x\\udc00y", "\\u00a0", "\\u0301", "\\u2800", "\\u115f", "\\u3164",
            "\\uffa0", "a\\u00a0b", "a\\u3000b", "a\\u2003b", "P\\u0430n", "\\u03b1lpha");

    @Test
    void k11_un_nombre_de_categoria_vacio_largo_o_con_caracteres_de_control_es_400_y_sin_pila_en_el_log(CapturedOutput salida) throws Exception {
        long antes = filas("SELECT count(*) FROM catalogo.categoria");
        int largoPrevio = salida.getAll().length();
        for (String malo : NOMBRES_MALOS) {
            MvcResult r = llamar(post(ADMIN), admin(), "{\"nombre\":\"%s\"}".formatted(malo));
            assertThat(r.getResponse().getStatus()).as("[%s]", malo).isEqualTo(400);
            assertThat(cuerpo(r).get("codigo").asText()).as("[%s]", malo).isEqualTo("NOMBRE_INVALIDO");
        }
        MvcResult largo = llamar(post(ADMIN), admin(), "{\"nombre\":\"%s\"}".formatted("a".repeat(101)));
        assertThat(largo.getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(post(ADMIN), admin(), "{}").getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(post(ADMIN), admin(), "{\"nombre\":null}").getResponse().getStatus()).isEqualTo(400);
        assertThat(filas("SELECT count(*) FROM catalogo.categoria")).as("no se guardo nada").isEqualTo(antes);
        assertThat(salida.getAll().substring(largoPrevio)).contains("codigo=NOMBRE_INVALIDO status=400")
                .doesNotContain("Exception").doesNotContain("\tat ").doesNotContain("ERROR");
        assertThat(largo.getResponse().getContentAsString()).doesNotContain("Exception").doesNotContain("mx.rutaluvianos");
        // Exactamente 100 si cabe.
        crearCategoria("n".repeat(100), null, "CERRADA");
    }

    @Test
    void k11_un_nombre_de_atributo_malo_es_400_sin_pila_y_sin_guardar_nada(CapturedOutput salida) throws Exception {
        JsonNode categoria = crearCategoria(unico("Sonda"), null, "ABIERTA");
        long antes = filas("SELECT count(*) FROM catalogo.atributo_categoria");
        int largoPrevio = salida.getAll().length();
        for (String malo : NOMBRES_MALOS) {
            MvcResult r = llamar(post("%s/%s/atributos".formatted(ADMIN, categoria.get("id").asText())), admin(),
                    "{\"nombre\":\"%s\",\"nivel\":\"PRODUCTO\"}".formatted(malo));
            assertThat(r.getResponse().getStatus()).as("[%s]", malo).isEqualTo(400);
            assertThat(cuerpo(r).get("codigo").asText()).as("[%s]", malo).isEqualTo("NOMBRE_INVALIDO");
        }
        assertThat(agregarAtributo(admin(), categoria.get("id").asText(), "a".repeat(101), "PRODUCTO", false, false)
                .getResponse().getStatus()).isEqualTo(400);
        assertThat(filas("SELECT count(*) FROM catalogo.atributo_categoria")).isEqualTo(antes);
        assertThat(salida.getAll().substring(largoPrevio)).contains("codigo=NOMBRE_INVALIDO status=400")
                .doesNotContain("Exception").doesNotContain("\tat ").doesNotContain("ERROR");
        ok(agregarAtributo(admin(), categoria.get("id").asText(), "a".repeat(100), "PRODUCTO", false, false), 201);
    }

    @Test
    void k11_un_cuerpo_que_no_es_json_o_con_tipos_equivocados_es_400_sin_pila(CapturedOutput salida) throws Exception {
        int largoPrevio = salida.getAll().length();
        for (String roto : List.of("{", "[]", "\"texto\"", "{\"nombre\":[\"a\"]}", "{\"nombre\":{\"x\":1}}", "{\"nombre\":\"x\",\"padreId\":\"no-es-uuid\"}",
                "{\"nombre\":\"x\",\"estadoApertura\":\"MEDIO\"}")) {
            MvcResult r = llamar(post(ADMIN), admin(), roto);
            assertThat(r.getResponse().getStatus()).as(roto).isIn(400, 415);
        }
        assertThat(salida.getAll().substring(largoPrevio)).doesNotContain("\tat ").doesNotContain("Exception");
    }

    @Test
    void k12_una_categoria_hija_trae_sus_atributos_y_los_de_su_padre() throws Exception {
        JsonNode padre = crearCategoria(unico("Escuela"), null, "ABIERTA");
        JsonNode hija = crearCategoria(unico("Cuadernos"), UUID.fromString(padre.get("id").asText()), "ABIERTA");
        JsonNode hermana = crearCategoria(unico("Plumas"), UUID.fromString(padre.get("id").asText()), "ABIERTA");
        ok(agregarAtributo(admin(), padre.get("id").asText(), "Marca", "PRODUCTO", true, true), 201);
        ok(agregarAtributo(admin(), hija.get("id").asText(), "Hojas", "ARTICULO", false, false), 201);

        JsonNode enPublico = buscarEnPublico(publico(), hija.get("nombre").asText());
        List<String> atributos = new ArrayList<>();
        enPublico.get("atributos").forEach(a -> atributos.add("%s:%s".formatted(a.get("nombre").asText(), a.get("heredado").asBoolean())));
        assertThat(atributos).containsExactly("Marca:true", "Hojas:false");
        JsonNode deLaHermana = buscarEnPublico(publico(), hermana.get("nombre").asText());
        assertThat(deLaHermana.get("atributos")).hasSize(1);
        assertThat(deLaHermana.get("atributos").iterator().next().get("nombre").asText()).isEqualTo("Marca");
        JsonNode delPadre = buscarEnPublico(publico(), padre.get("nombre").asText());
        assertThat(delPadre.get("atributos")).hasSize(1);
        assertThat(delPadre.get("atributos").iterator().next().get("heredado").asBoolean()).isFalse();

        JsonNode enAdmin = ok(llamar(get("%s/%s".formatted(ADMIN, hija.get("id").asText())), admin(), null), 200);
        List<String> deAdmin = new ArrayList<>();
        enAdmin.get("atributos").forEach(a -> deAdmin.add("%s:%s".formatted(a.get("nombre").asText(), a.get("heredado").asBoolean())));
        assertThat(deAdmin).containsExactly("Marca:true", "Hojas:false");
        assertThat(llamar(get("%s/%s".formatted(ADMIN, UUID.randomUUID())), admin(), null).getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void el_admin_cambia_un_atributo_con_version_y_no_cambia_su_nivel() throws Exception {
        JsonNode categoria = crearCategoria(unico("Telas"), null, "ABIERTA");
        String id = categoria.get("id").asText();
        JsonNode atributo = ok(agregarAtributo(admin(), id, "Color", "ARTICULO", false, false), 201);
        String ruta = "%s/%s/atributos/%s".formatted(ADMIN, id, atributo.get("id").asText());
        JsonNode cambiado = ok(llamar(put(ruta), admin(), "{\"nombre\":\"Color base\",\"obligatorio\":true,\"visibleEnFiltro\":true,\"nivel\":\"PRODUCTO\",\"version\":0}"), 200);
        assertThat(cambiado.get("nombre").asText()).isEqualTo("Color base");
        assertThat(cambiado.get("obligatorio").asBoolean()).isTrue();
        assertThat(cambiado.get("nivel").asText()).as("el nivel no se cambia").isEqualTo("ARTICULO");
        assertThat(cambiado.get("version").asLong()).isEqualTo(1);
        // Con la version vieja: 409. Sin version: 400. Otra categoria: 404.
        MvcResult vieja = llamar(put(ruta), admin(), "{\"obligatorio\":false,\"version\":0}");
        assertThat(vieja.getResponse().getStatus()).isEqualTo(409);
        assertThat(cuerpo(vieja).get("codigo").asText()).isEqualTo("VERSION_DESACTUALIZADA");
        assertThat(llamar(put(ruta), admin(), "{\"obligatorio\":false}").getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(put("%s/%s/atributos/%s".formatted(ADMIN, UUID.randomUUID(), atributo.get("id").asText())), admin(),
                "{\"obligatorio\":false,\"version\":1}").getResponse().getStatus()).isEqualTo(404);
        assertThat(filas("""
                SELECT count(*) FROM catalogo.auditoria WHERE accion = 'CAMBIAR_ATRIBUTO_CATEGORIA' AND resultado = 'ok'
                  AND entidad_id = '%s' AND (datos_antes->>'obligatorio')::boolean = false AND (datos_despues->>'obligatorio')::boolean = true
                """.formatted(atributo.get("id").asText()))).isEqualTo(1);
    }

    // ------------------------------------------------------------------ K13 y K14

    @Test
    void k13_no_existe_el_borrado_de_categorias_ni_de_atributos() throws Exception {
        JsonNode categoria = crearCategoria(unico("Permanente"), null, "ABIERTA");
        String id = categoria.get("id").asText();
        JsonNode atributo = ok(agregarAtributo(admin(), id, "Marca", "PRODUCTO", false, false), 201);
        String[] rutas = {ADMIN, "%s/%s".formatted(ADMIN, id), "%s/%s/atributos".formatted(ADMIN, id),
                "%s/%s/atributos/%s".formatted(ADMIN, id, atributo.get("id").asText()), PUBLICO,
                "%s/%s".formatted(PUBLICO, id)};
        for (String ruta : rutas) {
            int conAdmin = llamar(delete(ruta), admin(), null).getResponse().getStatus();
            assertThat(conAdmin).as("DELETE %s como admin", ruta).isIn(404, 405);
            int sinSesion = llamar(delete(ruta), null, null).getResponse().getStatus();
            assertThat(sinSesion).as("DELETE %s sin sesion", ruta).isIn(401, 404, 405);
        }
        assertThat(filas("SELECT count(*) FROM catalogo.categoria WHERE id = '%s'".formatted(id))).isEqualTo(1);
        assertThat(filas("SELECT count(*) FROM catalogo.atributo_categoria WHERE categoria_id = '%s'".formatted(id))).isEqualTo(1);
    }

    @Test
    void k14_la_respuesta_publica_no_trae_campos_internos_ni_auditoria() throws Exception {
        UUID adminId = UUID.randomUUID();
        JsonNode categoria = ok(llamar(post(ADMIN), admin(adminId), "{\"nombre\":\"%s\",\"estadoApertura\":\"ABIERTA\"}".formatted(unico("Visible"))), 201);
        ok(agregarAtributo(admin(adminId), categoria.get("id").asText(), "Marca", "PRODUCTO", true, true), 201);
        JsonNode arbol = publico();
        assertThat(fieldNames(arbol)).containsExactly("categorias");
        Set<String> clavesDeCategoria = new HashSet<>();
        Set<String> clavesDeAtributo = new HashSet<>();
        for (JsonNode raiz : arbol.get("categorias")) {
            recolectarClaves(raiz, clavesDeCategoria, clavesDeAtributo);
        }
        assertThat(clavesDeCategoria).containsExactlyInAnyOrder("id", "nombre", "atributos", "hijas");
        assertThat(clavesDeAtributo).containsExactlyInAnyOrder("nombre", "nivel", "obligatorio", "visibleEnFiltro", "heredado");
        String texto = arbol.toString();
        assertThat(texto).doesNotContain(adminId.toString()).doesNotContain("version").doesNotContain("creadoEn")
                .doesNotContain("actualizadoEn").doesNotContain("estadoApertura").doesNotContain("padreId")
                .doesNotContain("usuario").doesNotContain("auditoria").doesNotContain("evidencia").doesNotContain("creadoPor");
    }

    private static Set<String> fieldNames(JsonNode nodo) {
        Set<String> nombres = new java.util.LinkedHashSet<>();
        nodo.fieldNames().forEachRemaining(nombres::add);
        return nombres;
    }

    private static void recolectarClaves(JsonNode categoria, Set<String> categorias, Set<String> atributos) {
        categorias.addAll(fieldNames(categoria));
        categoria.get("atributos").forEach(a -> atributos.addAll(fieldNames(a)));
        categoria.get("hijas").forEach(h -> recolectarClaves(h, categorias, atributos));
    }

    // ------------------------------------------------------------------ K16

    @Test
    void k16_el_segundo_admin_con_la_version_vieja_recibe_409_y_no_pisa_el_cambio() throws Exception {
        JsonNode categoria = crearCategoria(unico("Disputada"), null, "ABIERTA");
        String id = categoria.get("id").asText();
        JsonNode primero = ok(cambiarCategoria(admin(), id, null, "CERRADA", 0L), 200);
        MvcResult segundo = cambiarCategoria(admin(), id, "Nombre del segundo", "ABIERTA", 0L);
        assertThat(segundo.getResponse().getStatus()).isEqualTo(409);
        assertThat(cuerpo(segundo).get("codigo").asText()).isEqualTo("VERSION_DESACTUALIZADA");
        assertThat(filas("SELECT count(*) FROM catalogo.categoria WHERE id = '%s' AND estado_apertura = 'CERRADA' AND version = 1 AND nombre = '%s'"
                .formatted(id, categoria.get("nombre").asText()))).isEqualTo(1);
        // Con la version vigente si.
        ok(cambiarCategoria(admin(), id, null, "ABIERTA", primero.get("version").asLong()), 200);
        // Sin version: 400, nunca pisa.
        assertThat(llamar(put("%s/%s".formatted(ADMIN, id)), admin(), "{\"estadoApertura\":\"CERRADA\"}").getResponse().getStatus()).isEqualTo(400);
        // Una version del futuro tampoco.
        assertThat(cambiarCategoria(admin(), id, null, "CERRADA", 99L).getResponse().getStatus()).isEqualTo(409);
    }

    @Test
    void k16_dos_admins_a_la_vez_con_la_misma_version_solo_uno_gana() throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            for (int ronda = 0; ronda < 8; ronda++) {
                JsonNode categoria = crearCategoria(unico("Carrera"), null, "ABIERTA");
                String id = categoria.get("id").asText();
                CountDownLatch salida = new CountDownLatch(1);
                List<Future<Integer>> resultados = new ArrayList<>();
                for (String estado : List.of("CERRADA", "ABIERTA")) {
                    String nombre = "CERRADA".equals(estado) ? "Gana cerrada %s".formatted(ronda) : "Gana abierta %s".formatted(ronda);
                    resultados.add(hilos.submit(() -> {
                        salida.await();
                        return cambiarCategoria(admin(), id, nombre + id.substring(0, 6), estado, 0L).getResponse().getStatus();
                    }));
                }
                salida.countDown();
                List<Integer> estados = new ArrayList<>();
                for (Future<Integer> f : resultados) {
                    estados.add(f.get());
                }
                assertThat(estados).as("ronda %d", ronda).containsExactlyInAnyOrder(200, 409);
                assertThat(filas("SELECT count(*) FROM catalogo.categoria WHERE id = '%s' AND version = 1".formatted(id))).isEqualTo(1);
                assertThat(filas("SELECT count(*) FROM catalogo.auditoria WHERE accion = 'CAMBIAR_CATEGORIA' AND resultado = 'ok' AND entidad_id = '%s'"
                        .formatted(id))).as("una sola auditoria de exito").isEqualTo(1);
            }
        } finally {
            hilos.shutdownNow();
        }
    }

    // ------------------------------------------------------------------ K17

    @Test
    void k17_si_falla_la_auditoria_el_cambio_se_cancela_y_la_respuesta_es_500_generica() throws Exception {
        JsonNode categoria = crearCategoria(unico("Auditada"), null, "ABIERTA");
        String id = categoria.get("id").asText();
        String nombreNuevo = unico("No debe existir");
        long categorias = filas("SELECT count(*) FROM catalogo.categoria");
        long atributos = filas("SELECT count(*) FROM catalogo.atributo_categoria");
        EscenarioDeApi.ejecutar(BASE, """
                CREATE FUNCTION catalogo.romper_auditoria_de_categorias() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    IF NEW.entidad IN ('categoria', 'atributo_categoria') AND NEW.resultado = 'ok' THEN
                        RAISE EXCEPTION 'auditoria rota a proposito';
                    END IF;
                    RETURN NEW;
                END; $$
                """, """
                CREATE TRIGGER trg_romper_auditoria_de_categorias BEFORE INSERT ON catalogo.auditoria
                FOR EACH ROW EXECUTE FUNCTION catalogo.romper_auditoria_de_categorias()
                """);
        try {
            MvcResult crear = llamar(post(ADMIN), admin(), "{\"nombre\":\"%s\"}".formatted(nombreNuevo));
            MvcResult cambiar = cambiarCategoria(admin(), id, null, "CERRADA", 0L);
            MvcResult atributo = agregarAtributo(admin(), id, "Marca", "PRODUCTO", false, false);
            for (MvcResult r : List.of(crear, cambiar, atributo)) {
                assertThat(r.getResponse().getStatus()).isEqualTo(500);
                assertThat(cuerpo(r).get("codigo").asText()).isEqualTo("ERROR_INTERNO");
                assertThat(r.getResponse().getContentAsString()).doesNotContain("auditoria rota").doesNotContain("SQL");
            }
            assertThat(filas("SELECT count(*) FROM catalogo.categoria")).isEqualTo(categorias);
            assertThat(filas("SELECT count(*) FROM catalogo.atributo_categoria")).isEqualTo(atributos);
            assertThat(filas("SELECT count(*) FROM catalogo.categoria WHERE id = '%s' AND estado_apertura = 'ABIERTA' AND version = 0".formatted(id)))
                    .as("el cambio se deshizo").isEqualTo(1);
        } finally {
            EscenarioDeApi.ejecutar(BASE, "DROP TRIGGER IF EXISTS trg_romper_auditoria_de_categorias ON catalogo.auditoria",
                    "DROP FUNCTION IF EXISTS catalogo.romper_auditoria_de_categorias()");
        }
        // Ya sana, la misma operacion funciona.
        ok(cambiarCategoria(admin(), id, null, "CERRADA", 0L), 200);
    }

    @Test
    void k17_cada_cambio_deja_exactamente_una_fila_de_auditoria_con_sus_datos() throws Exception {
        UUID adminId = UUID.randomUUID();
        long antes = filas("SELECT count(*) FROM catalogo.auditoria");
        JsonNode categoria = ok(llamar(post(ADMIN), admin(adminId), "{\"nombre\":\"%s\",\"estadoApertura\":\"ABIERTA\"}".formatted(unico("Contada"))), 201);
        assertThat(filas("SELECT count(*) FROM catalogo.auditoria")).isEqualTo(antes + 1);
        ok(cambiarCategoria(admin(adminId), categoria.get("id").asText(), null, "CERRADA", 0L), 200);
        assertThat(filas("SELECT count(*) FROM catalogo.auditoria")).isEqualTo(antes + 2);
        ok(agregarAtributo(admin(adminId), categoria.get("id").asText(), "Marca", "PRODUCTO", false, false), 201);
        assertThat(filas("SELECT count(*) FROM catalogo.auditoria")).isEqualTo(antes + 3);
        // Leer no audita.
        publico();
        ok(llamar(get(ADMIN), admin(adminId), null), 200);
        assertThat(filas("SELECT count(*) FROM catalogo.auditoria")).isEqualTo(antes + 3);
        assertThat(filas("SELECT count(*) FROM catalogo.auditoria WHERE usuario_id = '%s' AND resultado = 'ok' AND ip IS NOT NULL".formatted(adminId)))
                .isEqualTo(3);
    }

    // ------------------------------------------------------------------ N+1 (AGENTS.md) y rutas

    @Test
    void el_arbol_completo_se_lee_con_pocas_consultas_sin_una_por_categoria() throws Exception {
        SessionFactory sesiones = fabrica.unwrap(SessionFactory.class);
        publico();
        sesiones.getStatistics().clear();
        publico();
        long publicas = sesiones.getStatistics().getPrepareStatementCount();
        sesiones.getStatistics().clear();
        ok(llamar(get(ADMIN), admin(), null), 200);
        long deAdmin = sesiones.getStatistics().getPrepareStatementCount();
        assertThat(publicas).as("el arbol publico tiene mas de 30 categorias: no puede ser una consulta por categoria")
                .isBetween(1L, 3L);
        assertThat(deAdmin).isBetween(1L, 3L);
    }

    // ------------------------------------------------------------------ revisión: H-01, H-05, H-07, H-09

    @Test
    void h01_el_post_no_crea_categorias_prohibidas_ni_con_clave_duplicada_ni_con_padre() throws Exception {
        long prohibidas = filas("SELECT count(*) FROM catalogo.categoria WHERE estado_apertura = 'PROHIBIDA'");
        long total = filas("SELECT count(*) FROM catalogo.categoria");
        JsonNode padre = crearCategoria(unico("Padre de prohibida"), null, "ABIERTA");
        UUID adminId = UUID.randomUUID();
        MvcResult directa = llamar(post(ADMIN), admin(adminId), "{\"nombre\":\"Nueva prohibida\",\"estadoApertura\":\"PROHIBIDA\"}");
        assertThat(directa.getResponse().getStatus()).isEqualTo(409);
        assertThat(cuerpo(directa).get("codigo").asText()).isEqualTo("APERTURA_NO_PERMITIDA");
        MvcResult hija = llamar(post(ADMIN), admin(), "{\"nombre\":\"Hija prohibida\",\"padreId\":\"%s\",\"estadoApertura\":\"PROHIBIDA\"}"
                .formatted(padre.get("id").asText()));
        assertThat(hija.getResponse().getStatus()).isEqualTo(409);
        assertThat(cuerpo(hija).get("codigo").asText()).isEqualTo("APERTURA_NO_PERMITIDA");
        // Clave duplicada: la que cuenta es la ultima (o se rechaza el cuerpo); en ningun caso nace una prohibida.
        MvcResult duplicada = llamar(post(ADMIN), admin(),
                "{\"nombre\":\"Duplicada\",\"estadoApertura\":\"ABIERTA\",\"estadoApertura\":\"PROHIBIDA\"}");
        assertThat(duplicada.getResponse().getStatus()).isIn(400, 409);
        MvcResult duplicadaAlReves = llamar(post(ADMIN), admin(),
                "{\"nombre\":\"Duplicada al reves\",\"estadoApertura\":\"PROHIBIDA\",\"estadoApertura\":\"ABIERTA\"}");
        assertThat(duplicadaAlReves.getResponse().getStatus()).isIn(201, 400);
        // En minusculas o con otro texto: el cuerpo ni se lee.
        assertThat(llamar(post(ADMIN), admin(), "{\"nombre\":\"Minuscula\",\"estadoApertura\":\"prohibida\"}").getResponse().getStatus())
                .isEqualTo(400);
        assertThat(filas("SELECT count(*) FROM catalogo.categoria WHERE estado_apertura = 'PROHIBIDA'")).isEqualTo(prohibidas);
        assertThat(filas("SELECT count(*) FROM catalogo.categoria WHERE nombre IN ('Nueva prohibida', 'Hija prohibida', 'Duplicada', 'Minuscula')"))
                .isZero();
        assertThat(filas("SELECT count(*) FROM catalogo.categoria")).as("solo la del padre y, a lo mas, la de la clave duplicada al reves")
                .isBetween(total + 1, total + 2);
        assertThat(filas("""
                SELECT count(*) FROM catalogo.auditoria WHERE accion = 'CREAR_CATEGORIA' AND resultado = 'negado' AND usuario_id = '%s'
                """.formatted(adminId))).isEqualTo(1);
    }

    @Test
    void h05_dos_o_mas_admins_agregando_el_mismo_atributo_a_la_vez_dejan_uno_y_el_resto_recibe_409() throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(4);
        try {
            for (int ronda = 0; ronda < 30; ronda++) {
                JsonNode categoria = crearCategoria(unico("Carrera de atributos"), null, "ABIERTA");
                String id = categoria.get("id").asText();
                CountDownLatch salida = new CountDownLatch(1);
                List<Future<Integer>> resultados = new ArrayList<>();
                for (int hilo = 0; hilo < 4; hilo++) {
                    resultados.add(hilos.submit(() -> {
                        salida.await();
                        return agregarAtributo(admin(), id, "Marca", "PRODUCTO", false, false).getResponse().getStatus();
                    }));
                }
                salida.countDown();
                List<Integer> estados = new ArrayList<>();
                for (Future<Integer> f : resultados) {
                    estados.add(f.get());
                }
                assertThat(estados).as("ronda %d", ronda).containsExactlyInAnyOrder(201, 409, 409, 409);
                assertThat(filas("SELECT count(*) FROM catalogo.atributo_categoria WHERE categoria_id = '%s'".formatted(id)))
                        .as("ronda %d: un solo atributo", ronda).isEqualTo(1);
            }
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    void h07_un_admin_con_segundo_paso_pero_sin_sesion_activa_recibe_401_en_cada_ruta_de_administracion() throws Exception {
        JsonNode categoria = crearCategoria(unico("Sesion"), null, "ABIERTA");
        String id = categoria.get("id").asText();
        JsonNode atributo = ok(agregarAtributo(admin(), id, "Marca", "PRODUCTO", false, false), 201);
        long categoriasAntes = filas("SELECT count(*) FROM catalogo.categoria");
        long auditoriaAntes = filas("SELECT count(*) FROM catalogo.auditoria");
        List<java.util.function.Consumer<com.nimbusds.jwt.JWTClaimsSet.Builder>> sinSesionActiva = List.of(
                c -> c.claim("est", null),
                c -> c.claim("est", "PENDIENTE"),
                c -> c.claim("est", "SUSPENDIDO"),
                c -> c.claim("est", "activo"),
                c -> c.claim("est", List.of("ACTIVO")),
                c -> c.claim("sid", null),
                c -> c.claim("sid", "no-es-uuid"),
                c -> c.claim("sid", "1234"),
                c -> c.claim("sid", 7),
                c -> c.claim("sid", List.of(UUID.randomUUID().toString())));
        int caso = 0;
        for (var ajuste : sinSesionActiva) {
            String token = bearer(c -> {
                c.claim("amr", List.of("pwd", "mfa", "app"));
                ajuste.accept(c);
            }, UUID.randomUUID(), "admin");
            for (MockHttpServletRequestBuilder ruta : todasLasRutasDeAdmin(id, atributo.get("id").asText())) {
                MvcResult r = mvc.perform(ruta.header("Authorization", token)).andReturn();
                assertThat(r.getResponse().getStatus()).as("caso %d %s", caso, r.getRequest().getRequestURI()).isEqualTo(401);
                assertThat(cuerpo(r).get("codigo").asText()).isEqualTo("SESION_INVALIDA");
            }
            caso++;
        }
        assertThat(filas("SELECT count(*) FROM catalogo.categoria")).isEqualTo(categoriasAntes);
        assertThat(filas("SELECT count(*) FROM catalogo.auditoria")).isEqualTo(auditoriaAntes);
    }

    @Test
    void h09_head_y_options_de_la_ruta_publica_no_piden_sesion_y_los_de_administracion_si() throws Exception {
        MvcResult head = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head(PUBLICO)).andReturn();
        assertThat(head.getResponse().getStatus()).isEqualTo(200);
        MvcResult opciones = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options(PUBLICO)
                .header("Origin", "https://app.rutaluvianos.example").header("Access-Control-Request-Method", "GET")).andReturn();
        assertThat(opciones.getResponse().getStatus()).isNotEqualTo(401).isLessThan(500);
        assertThat(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options(ADMIN)).andReturn()
                .getResponse().getStatus()).isEqualTo(401);
        assertThat(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head(ADMIN)).andReturn()
                .getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void la_marca_de_administrador_muere_con_la_transaccion_y_no_queda_en_ninguna_conexion_del_pool() throws Exception {
        crearCategoria(unico("Marca"), null, "ABIERTA");
        ok(llamar(get(ADMIN), admin(), null), 200);
        List<java.sql.Connection> abiertas = new ArrayList<>();
        try {
            for (int i = 0; i < 10; i++) {
                abiertas.add(fuenteDeDatos.getConnection());
            }
            for (java.sql.Connection conexion : abiertas) {
                try (var consulta = conexion.createStatement();
                        var resultado = consulta.executeQuery("SELECT coalesce(current_setting('app.admin', true), '')")) {
                    resultado.next();
                    assertThat(resultado.getString(1)).isNotEqualTo("true");
                }
                // Y sin la marca la escritura directa de la aplicacion es rechazada por la base.
                try (var intento = conexion.createStatement()) {
                    org.assertj.core.api.Assertions.assertThatThrownBy(() -> intento.executeUpdate(
                            """
                            INSERT INTO catalogo.categoria (id, nombre, nombre_normalizado, estado_apertura, creado_en, actualizado_en)
                            VALUES (gen_random_uuid(), 'Colada', 'colada', 'ABIERTA', now(), now())
                            """))
                            .hasMessageContaining("row-level security");
                }
            }
        } finally {
            for (java.sql.Connection conexion : abiertas) {
                conexion.close();
            }
        }
    }

    @Test
    void la_ruta_publica_solo_acepta_get_sin_sesion_y_el_resto_de_metodos_exigen_sesion() throws Exception {
        assertThat(llamar(post(PUBLICO), null, "{}").getResponse().getStatus()).isEqualTo(401);
        assertThat(llamar(put(PUBLICO), null, "{}").getResponse().getStatus()).isEqualTo(401);
        // Con una sesion de un dueño la ruta publica tampoco escribe: no hay POST.
        assertThat(llamar(post(PUBLICO), "Bearer %s".formatted(TokensDePrueba.acceso(PAR, "dueno:%s".formatted(UUID.randomUUID()))), "{\"nombre\":\"x\"}")
                .getResponse().getStatus()).isIn(404, 405);
        assertThat(llamar(get(PUBLICO), null, null).getResponse().getContentType()).startsWith("application/json");
    }
}
