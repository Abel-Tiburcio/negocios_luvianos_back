package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
 * Lo que dejó el revisor del paso 4 (H1, H2, H6, H7 y los huecos R28 a R31): atributos obligatorios de nivel artículo en un
 * producto ya publicado, límites del plan con los cuatro campos explícitos y versión, SKU plegado igual en la aplicación y en la
 * base, claves JSON repetidas, categoría que se cierra o cambia sin revisar y versiones desfasadas en publicar, pausar y reactivar.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ProductosRevisionApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final Par PAR = TokensDePrueba.nuevoPar();
    private static final String ADMIN = "/v1/admin/negocios";

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.jwt.jwks-cache-ttl", () -> "PT1H");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.maximo", () -> "100000");
        registro.add("rutaluvianos.limite-de-tasa.por-usuario.maximo", () -> "100000");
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

    private static String dueno(UUID negocio) {
        return bearer(c -> { }, UUID.randomUUID(), "dueno:%s".formatted(negocio));
    }

    private static String admin() {
        return bearer(c -> c.claim("amr", List.of("pwd", "mfa", "app")), UUID.randomUUID(), "admin");
    }

    private static UUID negocio() {
        return EscenarioDeApi.crearNegocioActivo(BASE, "Revision %s".formatted(UUID.randomUUID().toString().substring(0, 8)));
    }

    private static String unico(String prefijo) {
        return "%s %s".formatted(prefijo, UUID.randomUUID().toString().substring(0, 8));
    }

    private static Map<String, Object> datos(Object... paresClaveValor) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < paresClaveValor.length; i += 2) {
            m.put((String) paresClaveValor[i], paresClaveValor[i + 1]);
        }
        return m;
    }

    private static Map<String, Object> articulo(String sku, Object stock) {
        return datos("sku", sku, "nombre", "Bolsa", "precio", 5, "stock", stock, "unidadVenta", "pieza");
    }

    private static String skuAleatorio() {
        return "SKU-%s".formatted(UUID.randomUUID().toString().substring(0, 8));
    }

    private MvcResult llamar(MockHttpServletRequestBuilder peticion, String autorizacion, Object cuerpo) throws Exception {
        if (autorizacion != null) {
            peticion.header("Authorization", autorizacion);
        }
        if (cuerpo != null) {
            peticion.contentType(MediaType.APPLICATION_JSON)
                    .content(cuerpo instanceof String texto ? texto : json.writeValueAsString(cuerpo));
        }
        return mvc.perform(peticion).andReturn();
    }

    private JsonNode ok(MvcResult r, int esperado) throws Exception {
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(esperado);
        return json.readTree(r.getResponse().getContentAsString());
    }

    private String codigo(MvcResult r, int esperado) throws Exception {
        return ok(r, esperado).get("codigo").asText();
    }

    private static String productos(UUID negocio) {
        return "/v1/negocios/%s/productos".formatted(negocio);
    }

    private static String productoRuta(UUID negocio, String producto) {
        return "%s/%s".formatted(productos(negocio), producto);
    }

    private static String articuloRuta(UUID negocio, String articulo) {
        return "/v1/negocios/%s/articulos/%s".formatted(negocio, articulo);
    }

    private static long cuantos(String sql) {
        return EscenarioDeApi.contar(BASE, sql);
    }

    private static String unaFila(String sql) {
        return EscenarioDeApi.textos(BASE, sql).getFirst();
    }

    private String categoria(String estado) throws Exception {
        return ok(llamar(post("/v1/admin/categorias"), admin(), datos("nombre", unico("Categoria"), "estadoApertura", estado)), 201)
                .get("id").asText();
    }

    private String atributo(String categoria, String nombre, String nivel, boolean obligatorio) throws Exception {
        return ok(llamar(post("/v1/admin/categorias/%s/atributos".formatted(categoria)), admin(),
                datos("nombre", nombre, "nivel", nivel, "obligatorio", obligatorio)), 201).get("id").asText();
    }

    private Map<String, Object> ficha(String categoria, List<Map<String, Object>> articulos) {
        return datos("nombre", "Producto", "categoriaId", categoria, "pesoKg", 0.5, "altoCm", 10, "anchoCm", 8, "largoCm", 12,
                "articulos", articulos);
    }

    private JsonNode crear(UUID negocio, Map<String, Object> cuerpo) throws Exception {
        return ok(llamar(post(productos(negocio)), dueno(negocio), cuerpo), 201);
    }

    private JsonNode publicar(UUID negocio, String producto) throws Exception {
        return ok(llamar(post(productoRuta(negocio, producto) + "/publicar"), dueno(negocio), null), 200);
    }

    // ------------------------------------------------------------------- H1

    @Test
    void h1_un_articulo_nuevo_en_un_producto_publicado_exige_los_atributos_obligatorios_de_nivel_articulo() throws Exception {
        UUID negocio = negocio();
        String categoria = categoria("ABIERTA");
        String sabor = atributo(categoria, "Sabor", "ARTICULO", true);
        atributo(categoria, "Nota", "ARTICULO", false);
        JsonNode p = crear(negocio, ficha(categoria, List.of(articulo(skuAleatorio(), 3))));
        String ruta = productoRuta(negocio, p.get("id").asText());
        // En BORRADOR todavía no se exige: se puede ir armando.
        ok(llamar(post(ruta + "/articulos"), dueno(negocio), articulo(skuAleatorio(), 1)), 201);
        for (JsonNode a : p.get("articulos")) {
            ok(llamar(put(articuloRuta(negocio, a.get("id").asText())), dueno(negocio),
                    datos("atributos", List.of(datos("atributoId", sabor, "valor", "Vainilla")))), 200);
        }
        // El segundo artículo (agregado en borrador) todavía no lo tiene: publicar lo dice.
        String falta = ok(llamar(post(ruta + "/publicar"), dueno(negocio), null), 400).get("detail").asText();
        assertThat(falta).contains("Sabor");
        String segundo = unaFila("SELECT id::text FROM catalogo.articulo WHERE producto_id = '%s' AND id NOT IN ('%s') LIMIT 1"
                .formatted(p.get("id").asText(), p.get("articulos").path(0).get("id").asText()));
        ok(llamar(put(articuloRuta(negocio, segundo)), dueno(negocio),
                datos("atributos", List.of(datos("atributoId", sabor, "valor", "Fresa")))), 200);
        assertThat(ok(llamar(post(ruta + "/publicar"), dueno(negocio), null), 200).get("estado").asText()).isEqualTo("ACTIVO");

        long antes = cuantos("SELECT count(*) FROM catalogo.articulo WHERE producto_id = '%s'".formatted(p.get("id").asText()));
        JsonNode rechazo = ok(llamar(post(ruta + "/articulos"), dueno(negocio), articulo(skuAleatorio(), 2)), 400);
        assertThat(rechazo.get("codigo").asText()).isEqualTo("PRODUCTO_NO_PUBLICABLE");
        assertThat(rechazo.get("detail").asText()).contains("Sabor").doesNotContain("Nota");
        assertThat(cuantos("SELECT count(*) FROM catalogo.articulo WHERE producto_id = '%s'".formatted(p.get("id").asText()))).isEqualTo(antes);
        // Pausado también cuenta: puede volver a ACTIVO, así que tampoco recibe un artículo incompleto.
        ok(llamar(post(ruta + "/pausar"), dueno(negocio), null), 200);
        assertThat(codigo(llamar(post(ruta + "/articulos"), dueno(negocio), articulo(skuAleatorio(), 2)), 400)).isEqualTo("PRODUCTO_NO_PUBLICABLE");
        ok(llamar(post(ruta + "/reactivar"), dueno(negocio), null), 200);
        // Con el atributo, sí; y el producto sigue ACTIVO sin romper R3/P7.
        Map<String, Object> completo = articulo(skuAleatorio(), 2);
        completo.put("atributos", List.of(datos("atributoId", sabor, "valor", "Chocolate")));
        ok(llamar(post(ruta + "/articulos"), dueno(negocio), completo), 201);
        assertThat(unaFila("SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(p.get("id").asText()))).isEqualTo("ACTIVO");
    }

    @Test
    void h1_editar_un_articulo_de_un_producto_publicado_tambien_exige_los_atributos_obligatorios() throws Exception {
        UUID negocio = negocio();
        String categoria = categoria("ABIERTA");
        JsonNode p = crear(negocio, ficha(categoria, List.of(articulo(skuAleatorio(), 3))));
        String aid = p.get("articulos").path(0).get("id").asText();
        publicar(negocio, p.get("id").asText());
        // Después de publicado, el admin vuelve obligatorio un atributo de artículo: editar el artículo ya no pasa sin él.
        String tamano = atributo(categoria, "Tamano", "ARTICULO", true);
        JsonNode rechazo = ok(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), datos("nombre", "Otro nombre")), 400);
        assertThat(rechazo.get("codigo").asText()).isEqualTo("PRODUCTO_NO_PUBLICABLE");
        assertThat(rechazo.get("detail").asText()).contains("Tamano");
        assertThat(unaFila("SELECT nombre_articulo FROM catalogo.articulo WHERE id = '%s'".formatted(aid))).isEqualTo("Bolsa");
        ok(llamar(put(articuloRuta(negocio, aid)), dueno(negocio),
                datos("nombre", "Otro nombre", "atributos", List.of(datos("atributoId", tamano, "valor", "Grande")))), 200);
        // Y una vez que lo tiene, editar solo el nombre vuelve a pasar.
        ok(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), datos("nombre", "Otro mas")), 200);
    }

    // ------------------------------------------------------------------- H2

    @Test
    void h2_los_limites_del_plan_exigen_los_cuatro_campos_y_la_version_cuando_ya_hay_fila() throws Exception {
        UUID negocio = negocio();
        String ruta = "%s/%s/limites-de-plan".formatted(ADMIN, negocio);
        EscenarioDeApi.ejecutar(BASE, "DELETE FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(negocio));
        // Un cuerpo vacío o incompleto NO quita los límites.
        assertThat(codigo(llamar(put(ruta), admin(), "{}"), 400)).isEqualTo("PETICION_INVALIDA");
        for (String faltante : List.of("maxProductos", "maxUnidades", "maxFotos", "maxZonas")) {
            Map<String, Object> cuerpo = datos("maxProductos", 1, "maxUnidades", 1, "maxFotos", 1, "maxZonas", 1);
            cuerpo.remove(faltante);
            assertThat(ok(llamar(put(ruta), admin(), cuerpo), 400).get("detail").asText()).as(faltante).contains(faltante);
        }
        assertThat(cuantos("SELECT count(*) FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(negocio))).isZero();
        // null escrito a propósito = sin límite.
        JsonNode primero = ok(llamar(put(ruta), admin(), "{\"maxProductos\":null,\"maxUnidades\":7,\"maxFotos\":null,\"maxZonas\":null}"), 200);
        assertThat(primero.get("maxProductos").isNull()).isTrue();
        assertThat(primero.get("maxUnidades").asInt()).isEqualTo(7);
        // Ya hay fila: {} sigue siendo 400 y nada cambia; y sin versión también.
        assertThat(codigo(llamar(put(ruta), admin(), "{}"), 400)).isEqualTo("PETICION_INVALIDA");
        assertThat(ok(llamar(put(ruta), admin(), datos("maxProductos", 1, "maxUnidades", 1, "maxFotos", 1, "maxZonas", 1)), 400)
                .get("detail").asText()).containsIgnoringCase("versi");
        assertThat(unaFila("SELECT coalesce(max_unidades::text, 'null') FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo("7");
        // Versión de otro momento: 409; la vigente: 200.
        assertThat(codigo(llamar(put(ruta), admin(), datos("maxProductos", 1, "maxUnidades", 1, "maxFotos", 1, "maxZonas", 1,
                "version", primero.get("version").asLong() + 5)), 409)).isEqualTo("VERSION_DESACTUALIZADA");
        JsonNode segundo = ok(llamar(put(ruta), admin(), datos("maxProductos", 2, "maxUnidades", 3, "maxFotos", 4, "maxZonas", 5,
                "version", primero.get("version").asLong())), 200);
        assertThat(segundo.get("maxZonas").asInt()).isEqualTo(5);
        // Una versión que no es entera: 400.
        assertThat(llamar(put(ruta), admin(), "{\"maxProductos\":1,\"maxUnidades\":1,\"maxFotos\":1,\"maxZonas\":1,\"version\":1.5}")
                .getResponse().getStatus()).isEqualTo(400);
    }

    // ------------------------------------------------------------------- H6

    private static String nfc(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFC);
    }

    private static String nfd(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD);
    }

    @Test
    void h6_el_sku_cafe_en_nfc_y_en_nfd_es_el_mismo_en_cuerpos_separados_y_en_el_mismo_cuerpo() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crear(negocio, datos("nombre", "Cafes", "articulos", List.of(articulo(nfc("CAFÉ-1"), 1))));
        assertThat(p.get("articulos").path(0).get("sku").asText()).isEqualTo(nfc("CAFÉ-1"));
        String ruta = productoRuta(negocio, p.get("id").asText()) + "/articulos";
        assertThat(codigo(llamar(post(ruta), dueno(negocio), articulo(nfd("CAFÉ-1"), 1)), 409)).isEqualTo("SKU_REPETIDO");
        assertThat(codigo(llamar(post(ruta), dueno(negocio), articulo(nfd("café-1"), 1)), 409)).isEqualTo("SKU_REPETIDO");
        // En el mismo cuerpo: 409 y no se guarda nada.
        long productos = cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio));
        assertThat(codigo(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Doble", "articulos",
                List.of(articulo(nfc("té-2"), 1), articulo(nfd("TÉ-2"), 1)))), 409)).isEqualTo("SKU_REPETIDO");
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(productos);
        // Editar el SKU de otro artículo a la forma NFD del existente: 409; a una distinta: 200.
        String otro = ok(llamar(post(ruta), dueno(negocio), articulo(skuAleatorio(), 1)), 201).get("id").asText();
        assertThat(codigo(llamar(put(articuloRuta(negocio, otro)), dueno(negocio), datos("sku", nfd("café-1"))), 409)).isEqualTo("SKU_REPETIDO");
        ok(llamar(put(articuloRuta(negocio, otro)), dueno(negocio), datos("sku", nfd("café-9"))), 200);
        assertThat(unaFila("SELECT sku FROM catalogo.articulo WHERE id = '%s'".formatted(otro))).isEqualTo(nfc("café-9"));
        // En otro negocio el mismo SKU sí es válido.
        UUID b = negocio();
        assertThat(llamar(post(productos(b)), dueno(b), datos("nombre", "Otro", "articulos", List.of(articulo(nfd("CAFÉ-1"), 1))))
                .getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void h6_la_i_con_punto_y_la_i_con_punto_combinado_son_el_mismo_sku() throws Exception {
        UUID negocio = negocio();
        String conPunto = "\u0130STANBUL-1";
        String combinado = "i\u0307stanbul-1";
        JsonNode p = crear(negocio, datos("nombre", "Turco", "articulos", List.of(articulo(conPunto, 1))));
        String ruta = productoRuta(negocio, p.get("id").asText()) + "/articulos";
        assertThat(codigo(llamar(post(ruta), dueno(negocio), articulo(combinado, 1)), 409)).isEqualTo("SKU_REPETIDO");
        assertThat(codigo(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Mismo cuerpo", "articulos",
                List.of(articulo("\u0130-7", 1), articulo("i\u0307-7", 1)))), 409)).isEqualTo("SKU_REPETIDO");
        // La «i» sin punto es otra cosa: 201.
        assertThat(llamar(post(ruta), dueno(negocio), articulo("istanbul-1", 1)).getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void h6_un_sku_con_ancho_completo_ligaduras_emoji_o_controles_es_400_y_no_se_guarda() throws Exception {
        UUID negocio = negocio();
        for (String malo : List.of("\uFF21\uFF22\uFF23-1", "\uFB01-1", "SKU-\uD83D\uDE00", "SKU\u200B1", "SKU\u00A01\u2028", "SKU;1", "SKU<1>")) {
            assertThat(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Malo", "articulos", List.of(articulo(malo, 1))))
                    .getResponse().getStatus()).as(malo).isEqualTo(400);
        }
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isZero();
        // Lo normal sigue pasando: letras con acento, números, guion, punto, barra y espacio.
        assertThat(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Bueno", "articulos",
                List.of(articulo("Ñandú 12.5/B_c-#3", 1)))).getResponse().getStatus()).isEqualTo(201);
    }

    // ------------------------------------------------------------------- H7

    @Test
    void h7_una_clave_repetida_en_el_cuerpo_es_400_en_cualquier_orden_y_no_guarda_nada() throws Exception {
        UUID negocio = negocio();
        String sku1 = skuAleatorio();
        String positivoPrimero = "{\"nombre\":\"Dup\",\"articulos\":[{\"sku\":\"%s\",\"nombre\":\"N\",\"precio\":5,\"precio\":-1,\"stock\":1,\"unidadVenta\":\"pieza\"}]}".formatted(sku1);
        String negativoPrimero = "{\"nombre\":\"Dup\",\"articulos\":[{\"sku\":\"%s\",\"nombre\":\"N\",\"precio\":-1,\"precio\":5,\"stock\":1,\"unidadVenta\":\"pieza\"}]}".formatted(sku1);
        for (String cuerpo : List.of(positivoPrimero, negativoPrimero, "{\"nombre\":\"A\",\"nombre\":\"B\"}")) {
            assertThat(llamar(post(productos(negocio)), dueno(negocio), cuerpo).getResponse().getStatus()).as(cuerpo).isEqualTo(400);
        }
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isZero();
        // También en el ajuste de stock y en los límites del plan.
        JsonNode p = crear(negocio, datos("nombre", "Bien", "articulos", List.of(articulo(skuAleatorio(), 4))));
        String aid = p.get("articulos").path(0).get("id").asText();
        assertThat(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio),
                "{\"stock\":1,\"stock\":999,\"motivo\":\"Conteo\",\"version\":0}").getResponse().getStatus()).isEqualTo(400);
        assertThat(unaFila("SELECT stock::text FROM catalogo.articulo WHERE id = '%s'".formatted(aid))).isEqualTo("4");
        assertThat(llamar(put("%s/%s/limites-de-plan".formatted(ADMIN, negocio)), admin(),
                "{\"maxProductos\":1,\"maxProductos\":null,\"maxUnidades\":1,\"maxFotos\":1,\"maxZonas\":1}").getResponse().getStatus()).isEqualTo(400);
        // Una clave repetida de un nombre distinto (mayúsculas) no es repetida: se ignora la desconocida como siempre.
        assertThat(llamar(post(productos(negocio)), dueno(negocio), "{\"nombre\":\"Ok\",\"Nombre\":\"Otro\"}").getResponse().getStatus()).isEqualTo(201);
    }

    // ------------------------------------------------------------- R28 · R29

    @Test
    void r28_reactivar_un_producto_cuya_categoria_se_cerro_despues_es_403_y_sigue_pausado() throws Exception {
        UUID negocio = negocio();
        MvcResult creada = llamar(post("/v1/admin/categorias"), admin(), datos("nombre", unico("Cambia"), "estadoApertura", "ABIERTA"));
        JsonNode categoria = ok(creada, 201);
        JsonNode p = crear(negocio, ficha(categoria.get("id").asText(), List.of(articulo(skuAleatorio(), 2))));
        String ruta = productoRuta(negocio, p.get("id").asText());
        publicar(negocio, p.get("id").asText());
        ok(llamar(post(ruta + "/pausar"), dueno(negocio), null), 200);
        ok(llamar(put("/v1/admin/categorias/%s".formatted(categoria.get("id").asText())), admin(),
                datos("estadoApertura", "CERRADA", "version", categoria.get("version").asLong())), 200);
        assertThat(codigo(llamar(post(ruta + "/reactivar"), dueno(negocio), null), 403)).isEqualTo("CATEGORIA_NO_PERMITIDA");
        assertThat(unaFila("SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(p.get("id").asText()))).isEqualTo("PAUSADO");
        // Autorizada otra vez por el admin, reactiva.
        ok(llamar(post("%s/%s/categorias-autorizadas".formatted(ADMIN, negocio)), admin(),
                datos("categoriaId", categoria.get("id").asText(), "evidencia", "Permiso de venta vigente")), 201);
        assertThat(ok(llamar(post(ruta + "/reactivar"), dueno(negocio), null), 200).get("estado").asText()).isEqualTo("ACTIVO");
    }

    @Test
    void r29_cambiar_la_categoria_de_un_producto_publicado_revisa_que_siga_siendo_publicable() throws Exception {
        UUID negocio = negocio();
        String origen = categoria("ABIERTA");
        String destinoProducto = categoria("ABIERTA");
        atributo(destinoProducto, "Marca", "PRODUCTO", true);
        String destinoArticulo = categoria("ABIERTA");
        atributo(destinoArticulo, "Sabor", "ARTICULO", true);
        JsonNode p = crear(negocio, ficha(origen, List.of(articulo(skuAleatorio(), 2))));
        String id = p.get("id").asText();
        String ruta = productoRuta(negocio, id);
        publicar(negocio, id);
        assertThat(ok(llamar(put(ruta), dueno(negocio), datos("categoriaId", destinoProducto)), 400).get("detail").asText()).contains("Marca");
        assertThat(ok(llamar(put(ruta), dueno(negocio), datos("categoriaId", destinoArticulo)), 400).get("detail").asText()).contains("Sabor");
        assertThat(unaFila("SELECT categoria_id::text FROM catalogo.producto WHERE id = '%s'".formatted(id))).isEqualTo(origen);
        // Pausado también: puede volver a ACTIVO, así que no se deja sin los atributos.
        ok(llamar(post(ruta + "/pausar"), dueno(negocio), null), 200);
        assertThat(llamar(put(ruta), dueno(negocio), datos("categoriaId", destinoProducto)).getResponse().getStatus()).isEqualTo(400);
        assertThat(unaFila("SELECT categoria_id::text FROM catalogo.producto WHERE id = '%s'".formatted(id))).isEqualTo(origen);
        // Un borrador sí puede cambiar de categoría sin tener todavía los atributos.
        JsonNode borrador = crear(negocio, ficha(origen, List.of(articulo(skuAleatorio(), 2))));
        ok(llamar(put(productoRuta(negocio, borrador.get("id").asText())), dueno(negocio), datos("categoriaId", destinoProducto)), 200);
    }

    // ------------------------------------------------------------- R30 · R31

    @Test
    void r30_publicar_con_una_version_desfasada_es_409_y_sigue_en_borrador() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crear(negocio, ficha(categoria("ABIERTA"), List.of(articulo(skuAleatorio(), 2))));
        String id = p.get("id").asText();
        String ruta = productoRuta(negocio, id);
        long vieja = p.get("version").asLong();
        JsonNode editado = ok(llamar(put(ruta), dueno(negocio), datos("descripcion", "Cambio de otra persona")), 200);
        assertThat(editado.get("version").asLong()).isGreaterThan(vieja);
        assertThat(codigo(llamar(post(ruta + "/publicar"), dueno(negocio), datos("version", vieja)), 409)).isEqualTo("VERSION_DESACTUALIZADA");
        assertThat(unaFila("SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(id))).isEqualTo("BORRADOR");
        assertThat(ok(llamar(post(ruta + "/publicar"), dueno(negocio), datos("version", editado.get("version").asLong())), 200)
                .get("estado").asText()).isEqualTo("ACTIVO");
    }

    @Test
    void r31_pausar_y_reactivar_con_una_version_desfasada_son_409_y_no_cambian_el_estado() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crear(negocio, ficha(categoria("ABIERTA"), List.of(articulo(skuAleatorio(), 2))));
        String id = p.get("id").asText();
        String ruta = productoRuta(negocio, id);
        JsonNode publicado = publicar(negocio, id);
        long vieja = publicado.get("version").asLong();
        JsonNode editado = ok(llamar(put(ruta), dueno(negocio), datos("descripcion", "Otro cambio")), 200);
        assertThat(codigo(llamar(post(ruta + "/pausar"), dueno(negocio), datos("version", vieja)), 409)).isEqualTo("VERSION_DESACTUALIZADA");
        assertThat(unaFila("SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(id))).isEqualTo("ACTIVO");
        JsonNode pausado = ok(llamar(post(ruta + "/pausar"), dueno(negocio), datos("version", editado.get("version").asLong())), 200);
        assertThat(codigo(llamar(post(ruta + "/reactivar"), dueno(negocio), datos("version", editado.get("version").asLong())), 409))
                .isEqualTo("VERSION_DESACTUALIZADA");
        assertThat(unaFila("SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(id))).isEqualTo("PAUSADO");
        assertThat(ok(llamar(post(ruta + "/reactivar"), dueno(negocio), datos("version", pausado.get("version").asLong())), 200)
                .get("estado").asText()).isEqualTo("ACTIVO");
        assertThat(llamar(get(ruta), dueno(negocio), null).getResponse().getStatus()).isEqualTo(200);
    }
}
