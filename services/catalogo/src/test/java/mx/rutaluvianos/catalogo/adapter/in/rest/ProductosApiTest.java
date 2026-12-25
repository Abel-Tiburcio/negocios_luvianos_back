package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 * Productos, artículos, stock y límites del plan de punta a punta (docs/84 §5.2; docs/88 P1 a P30): token RS256 real por JWKS,
 * PostgreSQL real, el rol de la aplicación sin BYPASSRLS y la RLS forzada. Cada prueba arma su propio negocio: no dependen del
 * orden ni comparten datos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ProductosApiTest {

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
        registro.add("rutaluvianos.listado.maximo", () -> "50");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.maximo", () -> "100000");
        registro.add("rutaluvianos.limite-de-tasa.por-usuario.maximo", () -> "100000");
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
    jakarta.persistence.EntityManagerFactory fabrica;

    // ------------------------------------------------------------------ ayudas

    private static String bearer(Consumer<JWTClaimsSet.Builder> ajuste, UUID usuario, String... roles) {
        return "Bearer %s".formatted(TokensDePrueba.firmar(PAR, ajuste, usuario, roles));
    }

    private static String dueno(UUID negocio) {
        return bearer(c -> { }, UUID.randomUUID(), "dueno:%s".formatted(negocio));
    }

    private static String encargado(UUID negocio) {
        return bearer(c -> { }, UUID.randomUUID(), "encargado:%s".formatted(negocio));
    }

    private static String empleado(UUID negocio) {
        return bearer(c -> { }, UUID.randomUUID(), "empleado:%s".formatted(negocio));
    }

    private static String admin(UUID usuario) {
        return bearer(c -> c.claim("amr", List.of("pwd", "mfa", "app")), usuario, "admin");
    }

    private static String admin() {
        return admin(UUID.randomUUID());
    }

    private static UUID negocio() {
        return EscenarioDeApi.crearNegocioActivo(BASE, "Abarrotes %s".formatted(UUID.randomUUID().toString().substring(0, 8)));
    }

    private static UUID negocio(Integer maxProductos, Integer maxUnidades) {
        return EscenarioDeApi.crearNegocioActivoConPlan(BASE, "Abarrotes %s".formatted(UUID.randomUUID().toString().substring(0, 8)),
                maxProductos, maxUnidades);
    }

    private static String abierta() {
        return EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Abarrotes'").getFirst();
    }

    private static String prohibida() {
        return EscenarioDeApi.textos(BASE,
                "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Animales vivos' AND estado_apertura = 'PROHIBIDA'").getFirst();
    }

    private static Map<String, Object> datos(Object... paresClaveValor) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < paresClaveValor.length; i += 2) {
            m.put((String) paresClaveValor[i], paresClaveValor[i + 1]);
        }
        return m;
    }

    private static Map<String, Object> articulo(String sku, Object precio, Object stock) {
        return datos("sku", sku, "nombre", "Bolsa %s".formatted(sku), "precio", precio, "costo", 12.5, "stock", stock,
                "unidadVenta", "pieza");
    }

    private static String sku() {
        return "SKU-%s".formatted(UUID.randomUUID().toString().substring(0, 8));
    }

    private static Map<String, Object> fichaCompleta(String nombre, List<Map<String, Object>> articulos) {
        return datos("nombre", nombre, "descripcion", "Rico y fresco", "categoriaId", abierta(), "pesoKg", 0.5, "altoCm", 10,
                "anchoCm", 8, "largoCm", 12, "articulos", articulos);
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

    private JsonNode cuerpo(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    private JsonNode ok(MvcResult r, int esperado) throws Exception {
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(esperado);
        return cuerpo(r);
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

    private JsonNode crearProducto(UUID negocio, Map<String, Object> cuerpo) throws Exception {
        return ok(llamar(post(productos(negocio)), dueno(negocio), cuerpo), 201);
    }

    /** Un producto con un artículo de {@code stock} unidades, ya publicado. */
    private JsonNode productoPublicado(UUID negocio, int stock) throws Exception {
        JsonNode p = crearProducto(negocio, fichaCompleta("Galletas", List.of(articulo(sku(), 25.5, stock))));
        return ok(llamar(post(productoRuta(negocio, p.get("id").asText()) + "/publicar"), dueno(negocio), null), 200);
    }

    private JsonNode detalle(UUID negocio, String producto) throws Exception {
        return ok(llamar(get(productoRuta(negocio, producto)), dueno(negocio), null), 200);
    }

    private static long cuantos(String sql) {
        return EscenarioDeApi.contar(BASE, sql);
    }

    private static String unaFila(String sql) {
        return EscenarioDeApi.textos(BASE, sql).getFirst();
    }

    // ---------------------------------------------------------------- P1 · P3

    @Test
    void p1_crea_producto_borrador_con_articulos_y_precio_decimal_de_dos_cifras() throws Exception {
        UUID negocio = negocio();
        JsonNode p = ok(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "  Galletas  ", "articulos",
                List.of(articulo(sku(), 25.5, 4), articulo(sku(), "10", 0)))), 201);
        assertThat(p.get("estado").asText()).isEqualTo("BORRADOR");
        assertThat(p.get("nombre").asText()).isEqualTo("Galletas");
        assertThat(p.get("negocioId").asText()).isEqualTo(negocio.toString());
        assertThat(p.get("articulos")).hasSize(2);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT precio_lista::text FROM catalogo.articulo WHERE producto_id = '%s' ORDER BY precio_lista DESC"
                .formatted(p.get("id").asText()))).containsExactly("25.50", "10.00");
        // El encargado también crea.
        assertThat(llamar(post(productos(negocio)), encargado(negocio), datos("nombre", "Pan")).getResponse().getStatus()).isEqualTo(201);
        // Un producto sin artículos se guarda como borrador (se completa antes de publicar).
        assertThat(ok(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Solo nombre")), 201).get("articulos")).isEmpty();
    }

    @Test
    void p3_sin_rol_empleado_o_rol_de_otro_negocio_es_403_identico_exista_o_no_el_negocio() throws Exception {
        UUID existente = negocio();
        UUID inexistente = UUID.randomUUID();
        UUID propio = negocio();
        JsonNode producto = crearProducto(existente, datos("nombre", "De otro"));
        String pid = producto.get("id").asText();
        String aid = ok(llamar(post(productoRuta(existente, pid) + "/articulos"), dueno(existente), articulo(sku(), 5, 1)), 201).get("id").asText();
        String[] ajenos = {empleado(existente), dueno(propio), bearer(c -> { }, UUID.randomUUID()), encargado(propio)};
        for (String token : ajenos) {
            JsonNode enExistente = ok(llamar(post(productos(existente)), token, datos("nombre", "x")), 403);
            JsonNode enInexistente = ok(llamar(post(productos(inexistente)), token, datos("nombre", "x")), 403);
            assertThat(enExistente.get("codigo").asText()).isEqualTo("SIN_PERMISO").isEqualTo(enInexistente.get("codigo").asText());
            assertThat(enExistente.get("detail")).isEqualTo(enInexistente.get("detail"));
            assertThat(enExistente.get("title")).isEqualTo(enInexistente.get("title"));
            assertThat(llamar(put(productoRuta(existente, pid)), token, datos("nombre", "y")).getResponse().getStatus()).isEqualTo(403);
            assertThat(llamar(put(articuloRuta(existente, aid)), token, datos("nombre", "y")).getResponse().getStatus()).isEqualTo(403);
            assertThat(llamar(put(articuloRuta(existente, aid) + "/stock"), token, datos("stock", 3, "motivo", "x", "version", 0)).getResponse().getStatus()).isEqualTo(403);
            assertThat(llamar(post(productoRuta(existente, pid) + "/publicar"), token, null).getResponse().getStatus()).isEqualTo(403);
            assertThat(llamar(post(productoRuta(existente, pid) + "/pausar"), token, null).getResponse().getStatus()).isEqualTo(403);
        }
        // Un empleado sí LEE, pero no escribe.
        assertThat(llamar(get(productos(existente)), empleado(existente), null).getResponse().getStatus()).isEqualTo(200);
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(existente))).isEqualTo(1);
        assertThat(unaFila("SELECT nombre FROM catalogo.producto WHERE id = '%s'".formatted(pid))).isEqualTo("De otro");
    }

    // ------------------------------------------------------------- P2 negocio

    @Test
    void p2_un_negocio_que_no_esta_activo_no_crea_productos_ni_articulos_ni_publica() throws Exception {
        for (String estado : List.of("BORRADOR", "EN_REVISION", "SUSPENDIDO")) {
            UUID negocio = negocio();
            JsonNode p = crearProducto(negocio, fichaCompleta("Antes", List.of(articulo(sku(), 5, 3))));
            EscenarioDeApi.ejecutar(BASE, "SET session_replication_role = replica", """
                    UPDATE catalogo.negocio SET estado = '%s', motivo_suspension = %s WHERE id = '%s'
                    """.formatted(estado, estado.equals("SUSPENDIDO") ? "'Quejas'" : "NULL", negocio));
            assertThat(codigo(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Nuevo")), 409)).as(estado).isEqualTo("NEGOCIO_NO_ACTIVO");
            assertThat(codigo(llamar(post(productoRuta(negocio, p.get("id").asText()) + "/articulos"), dueno(negocio), articulo(sku(), 5, 1)), 409))
                    .isEqualTo("NEGOCIO_NO_ACTIVO");
            assertThat(codigo(llamar(post(productoRuta(negocio, p.get("id").asText()) + "/publicar"), dueno(negocio), null), 409))
                    .isEqualTo("NEGOCIO_NO_ACTIVO");
            assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(1);
            assertThat(cuantos("SELECT count(*) FROM catalogo.articulo WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(1);
        }
    }

    @Test
    void p2_un_negocio_suspendido_no_reactiva_un_producto_pausado_pero_si_edita_y_pausa() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crearProducto(negocio, fichaCompleta("Pausable", List.of(articulo(sku(), 5, 3))));
        String ruta = productoRuta(negocio, p.get("id").asText());
        assertThat(llamar(post(ruta + "/publicar"), dueno(negocio), null).getResponse().getStatus()).isEqualTo(200);
        EscenarioDeApi.ejecutar(BASE, "SET session_replication_role = replica", """
                UPDATE catalogo.negocio SET estado = 'SUSPENDIDO', motivo_suspension = 'Quejas' WHERE id = '%s'
                """.formatted(negocio));
        assertThat(llamar(post(ruta + "/pausar"), dueno(negocio), null).getResponse().getStatus()).isEqualTo(200);
        assertThat(codigo(llamar(post(ruta + "/reactivar"), dueno(negocio), null), 409)).isEqualTo("NEGOCIO_NO_ACTIVO");
        assertThat(unaFila("SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(p.get("id").asText()))).isEqualTo("PAUSADO");
        assertThat(llamar(put(ruta), dueno(negocio), "{\"descripcion\":\"Sigue editable\"}").getResponse().getStatus()).isEqualTo(200);
    }

    // --------------------------------------------------------------- P4 · P5

    @Test
    void p4_un_precio_que_no_es_dinero_valido_es_400_y_no_guarda_nada() throws Exception {
        UUID negocio = negocio();
        for (String precio : List.of("0", "0.00", "-1", "-0.01", "1.234", "10.001", "\"abc\"", "\"NaN\"", "1e999", "12345678901",
                "99999999999.99", "null", "true", "[]", "{}")) {
            String cuerpo = "{\"nombre\":\"P\",\"articulos\":[{\"sku\":\"%s\",\"nombre\":\"A\",\"precio\":%s,\"stock\":1,\"unidadVenta\":\"pieza\"}]}"
                    .formatted(sku(), precio);
            assertThat(llamar(post(productos(negocio)), dueno(negocio), cuerpo).getResponse().getStatus()).as(precio).isEqualTo(400);
        }
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isZero();
        // El límite de lo que cabe: 10 enteros y 2 decimales.
        assertThat(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Caro", "articulos",
                List.of(articulo(sku(), "9999999999.99", 1)))).getResponse().getStatus()).isEqualTo(201);
        // Un precio con 1 decimal o sin decimales se guarda con 2 (nunca como flotante).
        JsonNode p = crearProducto(negocio, datos("nombre", "Barato", "articulos", List.of(articulo(sku(), "0.1", 1))));
        assertThat(unaFila("SELECT precio_lista::text FROM catalogo.articulo WHERE producto_id = '%s'".formatted(p.get("id").asText()))).isEqualTo("0.10");
        // Y el cambio de precio de un artículo existente también se valida.
        String aid = p.get("articulos").path(0).get("id").asText();
        for (String precio : List.of("0", "-5", "1.999", "\"x\"")) {
            assertThat(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), "{\"precio\":%s}".formatted(precio)).getResponse().getStatus()).as(precio).isEqualTo(400);
        }
        assertThat(unaFila("SELECT precio_lista::text FROM catalogo.articulo WHERE id = '%s'".formatted(aid))).isEqualTo("0.10");
    }

    @Test
    void p5_el_costo_negativo_es_400_pero_cero_y_nulo_se_permiten() throws Exception {
        UUID negocio = negocio();
        for (String costo : List.of("-1", "-0.01", "1.234", "\"x\"")) {
            String cuerpo = "{\"nombre\":\"P\",\"articulos\":[{\"sku\":\"%s\",\"nombre\":\"A\",\"precio\":5,\"costo\":%s,\"stock\":1,\"unidadVenta\":\"pieza\"}]}"
                    .formatted(sku(), costo);
            assertThat(llamar(post(productos(negocio)), dueno(negocio), cuerpo).getResponse().getStatus()).as(costo).isEqualTo(400);
        }
        Map<String, Object> cero = articulo(sku(), 5, 1);
        cero.put("costo", 0);
        Map<String, Object> nulo = articulo(sku(), 5, 1);
        nulo.put("costo", null);
        JsonNode p = crearProducto(negocio, datos("nombre", "Con costos", "articulos", List.of(cero, nulo)));
        assertThat(EscenarioDeApi.textos(BASE, "SELECT coalesce(costo::text, 'nulo') FROM catalogo.articulo WHERE producto_id = '%s' ORDER BY sku"
                .formatted(p.get("id").asText()))).containsExactlyInAnyOrder("0.00", "nulo");
        String aid = p.get("articulos").path(0).get("id").asText();
        assertThat(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), datos("costo", -3)).getResponse().getStatus()).isEqualTo(400);
    }

    // --------------------------------------------------------- P6 · P7 · P8 · P9

    @Test
    void p6_p9_publicar_dice_todo_lo_que_falta_y_un_borrador_si_se_guarda_incompleto() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crearProducto(negocio, datos("nombre", "Incompleto"));
        String ruta = productoRuta(negocio, p.get("id").asText());
        JsonNode falta = ok(llamar(post(ruta + "/publicar"), dueno(negocio), null), 400);
        assertThat(falta.get("codigo").asText()).isEqualTo("PRODUCTO_NO_PUBLICABLE");
        assertThat(falta.get("detail").asText()).containsIgnoringCase("peso").containsIgnoringCase("alto").containsIgnoringCase("ancho")
                .containsIgnoringCase("largo").containsIgnoringCase("categor").containsIgnoringCase("artículo");
        // Con la ficha completa pero sin artículo: falta solo el artículo.
        ok(llamar(put(ruta), dueno(negocio), datos("categoriaId", abierta(), "pesoKg", 1.25, "altoCm", 5, "anchoCm", 5, "largoCm", 5)), 200);
        JsonNode sinArticulo = ok(llamar(post(ruta + "/publicar"), dueno(negocio), null), 400);
        assertThat(sinArticulo.get("detail").asText()).containsIgnoringCase("artículo").doesNotContainIgnoringCase("peso");
        // Un artículo con stock 0 tampoco sirve (P9: precio y stock).
        String aid = ok(llamar(post(ruta + "/articulos"), dueno(negocio), articulo(sku(), 5, 0)), 201).get("id").asText();
        assertThat(codigo(llamar(post(ruta + "/publicar"), dueno(negocio), null), 400)).isEqualTo("PRODUCTO_NO_PUBLICABLE");
        assertThat(unaFila("SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(p.get("id").asText()))).isEqualTo("BORRADOR");
        // Sin peso pero con todo lo demás: sigue sin poder.
        UUID otro = negocio();
        JsonNode q = crearProducto(otro, datos("nombre", "Sin peso", "categoriaId", abierta(), "altoCm", 1, "anchoCm", 1, "largoCm", 1,
                "articulos", List.of(articulo(sku(), 5, 2))));
        String qr = productoRuta(otro, q.get("id").asText());
        assertThat(ok(llamar(post(qr + "/publicar"), dueno(otro), null), 400).get("detail").asText()).containsIgnoringCase("peso");
        // Completo: se publica y queda ACTIVO.
        ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 2, "motivo", "Llegó mercancía", "version", 0)), 200);
        assertThat(ok(llamar(post(ruta + "/publicar"), dueno(negocio), null), 200).get("estado").asText()).isEqualTo("ACTIVO");
    }

    @Test
    void p7_un_atributo_obligatorio_de_la_categoria_se_nombra_y_se_exige_al_publicar() throws Exception {
        UUID negocio = negocio();
        String categoria = ok(llamar(post("/v1/admin/categorias"), admin(),
                datos("nombre", "Con atributos %s".formatted(UUID.randomUUID().toString().substring(0, 8)), "estadoApertura", "ABIERTA")), 201).get("id").asText();
        String marca = ok(llamar(post("/v1/admin/categorias/%s/atributos".formatted(categoria)), admin(),
                datos("nombre", "Marca", "nivel", "PRODUCTO", "obligatorio", true)), 201).get("id").asText();
        String sabor = ok(llamar(post("/v1/admin/categorias/%s/atributos".formatted(categoria)), admin(),
                datos("nombre", "Sabor", "nivel", "ARTICULO", "obligatorio", true)), 201).get("id").asText();
        ok(llamar(post("/v1/admin/categorias/%s/atributos".formatted(categoria)), admin(),
                datos("nombre", "Nota", "nivel", "PRODUCTO", "obligatorio", false)), 201);
        Map<String, Object> ficha = fichaCompleta("Con atributos", List.of(articulo(sku(), 5, 3)));
        ficha.put("categoriaId", categoria);
        JsonNode p = crearProducto(negocio, ficha);
        String ruta = productoRuta(negocio, p.get("id").asText());
        String aid = p.get("articulos").path(0).get("id").asText();
        String falta = ok(llamar(post(ruta + "/publicar"), dueno(negocio), null), 400).get("detail").asText();
        assertThat(falta).contains("Marca").contains("Sabor").doesNotContain("Nota");
        ok(llamar(put(ruta), dueno(negocio), datos("atributos", List.of(datos("atributoId", marca, "valor", "Marinela")))), 200);
        assertThat(ok(llamar(post(ruta + "/publicar"), dueno(negocio), null), 400).get("detail").asText()).doesNotContain("Marca").contains("Sabor");
        // Un atributo de producto no se puede poner en un artículo, ni uno ajeno a la categoría, ni repetido.
        assertThat(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), datos("atributos", List.of(datos("atributoId", marca, "valor", "x")))).getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), datos("atributos", List.of(datos("atributoId", UUID.randomUUID(), "valor", "x")))).getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), datos("atributos", List.of(datos("atributoId", sabor, "valor", "a"), datos("atributoId", sabor, "valor", "b")))).getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), datos("atributos", List.of(datos("atributoId", sabor, "valor", "  ")))).getResponse().getStatus()).isEqualTo(400);
        ok(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), datos("atributos", List.of(datos("atributoId", sabor, "valor", "Vainilla")))), 200);
        assertThat(ok(llamar(post(ruta + "/publicar"), dueno(negocio), null), 200).get("estado").asText()).isEqualTo("ACTIVO");
        JsonNode completo = detalle(negocio, p.get("id").asText());
        assertThat(completo.get("atributos")).hasSize(1);
        assertThat(completo.get("articulos").path(0).get("atributos").path(0).get("valor").asText()).isEqualTo("Vainilla");
    }

    @Test
    void p8_una_categoria_cerrada_prohibida_o_inexistente_es_403_identico_al_crear_editar_y_publicar() throws Exception {
        UUID negocio = negocio();
        String cerrada = ok(llamar(post("/v1/admin/categorias"), admin(),
                datos("nombre", "Cerrada %s".formatted(UUID.randomUUID().toString().substring(0, 8)), "estadoApertura", "CERRADA")), 201).get("id").asText();
        JsonNode p = crearProducto(negocio, datos("nombre", "Normal"));
        String ruta = productoRuta(negocio, p.get("id").asText());
        List<JsonNode> respuestas = new ArrayList<>();
        for (String categoria : List.of(cerrada, prohibida(), UUID.randomUUID().toString())) {
            respuestas.add(ok(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Con categoría mala", "categoriaId", categoria)), 403));
            respuestas.add(ok(llamar(put(ruta), dueno(negocio), datos("categoriaId", categoria)), 403));
        }
        for (JsonNode r : respuestas) {
            assertThat(r.get("codigo").asText()).isEqualTo("CATEGORIA_NO_PERMITIDA");
            assertThat(r.get("detail")).isEqualTo(respuestas.getFirst().get("detail"));
        }
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(1);
        // Si el admin autoriza la cerrada a ese negocio, sí se puede elegir.
        ok(llamar(post("%s/%s/categorias-autorizadas".formatted(ADMIN, negocio)), admin(),
                datos("categoriaId", cerrada, "evidencia", "Licencia 123")), 201);
        ok(llamar(put(ruta), dueno(negocio), datos("categoriaId", cerrada)), 200);
        // Si luego se prohíbe o se le quita la autorización, ya no se publica ni se reactiva con esa categoría.
        EscenarioDeApi.ejecutar(BASE, "DELETE FROM catalogo.negocio_categoria_autorizada WHERE negocio_id = '%s'".formatted(negocio));
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.producto SET peso_kg = 1, alto_cm = 1, ancho_cm = 1, largo_cm = 1 WHERE id = '%s'".formatted(p.get("id").asText()));
        ok(llamar(post(ruta + "/articulos"), dueno(negocio), articulo(sku(), 5, 2)), 201);
        assertThat(codigo(llamar(post(ruta + "/publicar"), dueno(negocio), null), 403)).isEqualTo("CATEGORIA_NO_PERMITIDA");
    }

    // ----------------------------------------------------- P10 · P11 · P12 · P13

    @Test
    void p10_el_borde_exacto_del_limite_de_productos_y_los_pausados_cuentan() throws Exception {
        UUID negocio = negocio(3, null);
        crearProducto(negocio, datos("nombre", "Uno"));
        JsonNode dos = productoPublicado(negocio, 2);
        crearProducto(negocio, datos("nombre", "Tres (3 de 3)"));
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(3);
        JsonNode rechazo = ok(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Cuatro")), 409);
        assertThat(rechazo.get("codigo").asText()).isEqualTo("LIMITE_DE_PLAN");
        assertThat(rechazo.get("detail").asText()).contains("3");
        // Los pausados cuentan: pausar no libera lugar.
        ok(llamar(post(productoRuta(negocio, dos.get("id").asText()) + "/pausar"), dueno(negocio), null), 200);
        assertThat(codigo(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Cuatro")), 409)).isEqualTo("LIMITE_DE_PLAN");
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(3);
        // El contador «3 de 3».
        JsonNode lista = ok(llamar(get(productos(negocio)), dueno(negocio), null), 200);
        assertThat(lista.get("contador").get("productos").asInt()).isEqualTo(3);
        assertThat(lista.get("contador").get("limiteProductos").asInt()).isEqualTo(3);
        assertThat(lista.get("contador").get("planConfigurado").asBoolean()).isTrue();
    }

    @Test
    void p11_el_borde_exacto_del_limite_de_unidades_al_ajustar_crear_articulo_y_crear_producto() throws Exception {
        UUID negocio = negocio(null, 50);
        JsonNode p = productoPublicado(negocio, 48);
        String ruta = productoRuta(negocio, p.get("id").asText());
        String aid = p.get("articulos").path(0).get("id").asText();
        // 48 + 5 > 50
        JsonNode rechazo = ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 53, "motivo", "Compra", "version", 0)), 409);
        assertThat(rechazo.get("codigo").asText()).isEqualTo("LIMITE_DE_PLAN");
        assertThat(rechazo.get("detail").asText()).contains("50");
        assertThat(unaFila("SELECT stock::text FROM catalogo.articulo WHERE id = '%s'".formatted(aid))).isEqualTo("48");
        // 48 + 3 > 50 al agregar un artículo, 48 + 2 = 50 cabe (borde).
        assertThat(codigo(llamar(post(ruta + "/articulos"), dueno(negocio), articulo(sku(), 5, 3)), 409)).isEqualTo("LIMITE_DE_PLAN");
        ok(llamar(post(ruta + "/articulos"), dueno(negocio), articulo(sku(), 5, 2)), 201);
        // Otro producto nuevo con 1 unidad: 50 + 1 > 50.
        assertThat(codigo(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Otro", "articulos", List.of(articulo(sku(), 5, 1)))), 409)).isEqualTo("LIMITE_DE_PLAN");
        // Con stock 0 sí cabe, y bajar el stock siempre se permite.
        ok(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Otro", "articulos", List.of(articulo(sku(), 5, 0)))), 201);
        ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 40, "motivo", "Merma", "version", 0)), 200);
        // Ahora hay 42: subir a 48 son 6 más = 48 total, cabe.
        ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 48, "motivo", "Compra", "version", 1)), 200);
        // Un plan reducido por debajo de lo que ya hay no impide bajar el stock.
        EscenarioDeApi.fijarPlan(BASE, negocio, null, 10);
        ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 30, "motivo", "Merma", "version", 2)), 200);
        assertThat(codigo(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 31, "motivo", "x", "version", 3)), 409)).isEqualTo("LIMITE_DE_PLAN");
    }

    @Test
    void p12_sin_fila_de_limites_no_se_crea_nada_y_no_se_inventa_un_plan() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crearProducto(negocio, datos("nombre", "Antes del plan borrado", "articulos", List.of(articulo(sku(), 5, 3))));
        String aid = p.get("articulos").path(0).get("id").asText();
        EscenarioDeApi.ejecutar(BASE, "DELETE FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(negocio));
        assertThat(codigo(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Nuevo")), 409)).isEqualTo("PLAN_NO_CONFIGURADO");
        assertThat(codigo(llamar(post(productoRuta(negocio, p.get("id").asText()) + "/articulos"), dueno(negocio), articulo(sku(), 5, 0)), 409)).isEqualTo("PLAN_NO_CONFIGURADO");
        assertThat(codigo(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 4, "motivo", "x", "version", 0)), 409)).isEqualTo("PLAN_NO_CONFIGURADO");
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(1);
        assertThat(cuantos("SELECT count(*) FROM catalogo.articulo WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(1);
        JsonNode lista = ok(llamar(get(productos(negocio)), dueno(negocio), null), 200);
        assertThat(lista.get("contador").get("planConfigurado").asBoolean()).isFalse();
        assertThat(lista.get("contador").get("limiteProductos").isNull()).isTrue();
    }

    @Test
    void p13_un_limite_nulo_es_sin_limite_y_un_limite_cero_impide_crear() throws Exception {
        UUID sinLimite = negocio(null, null);
        for (int i = 0; i < 6; i++) {
            crearProducto(sinLimite, datos("nombre", "P%d".formatted(i), "articulos", List.of(articulo(sku(), 5, 1000))));
        }
        UUID cero = negocio(0, 0);
        assertThat(codigo(llamar(post(productos(cero)), dueno(cero), datos("nombre", "Ninguno")), 409)).isEqualTo("LIMITE_DE_PLAN");
        UUID sinUnidades = negocio(null, 0);
        assertThat(codigo(llamar(post(productos(sinUnidades)), sinUnidades == null ? null : dueno(sinUnidades),
                datos("nombre", "Con stock", "articulos", List.of(articulo(sku(), 5, 1)))), 409)).isEqualTo("LIMITE_DE_PLAN");
        ok(llamar(post(productos(sinUnidades)), dueno(sinUnidades), datos("nombre", "Sin stock", "articulos", List.of(articulo(sku(), 5, 0)))), 201);
        assertThat(ok(llamar(get(productos(sinLimite)), dueno(sinLimite), null), 200).get("contador").get("limiteUnidades").isNull()).isTrue();
    }

    // -------------------------------------------------------------------- P14

    @Test
    void p14_el_admin_fija_los_limites_con_antes_y_despues_y_el_duenio_no_puede_cambiar_el_suyo() throws Exception {
        UUID negocio = negocio();
        String ruta = "%s/%s/limites-de-plan".formatted(ADMIN, negocio);
        EscenarioDeApi.ejecutar(BASE, "DELETE FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(negocio));
        UUID adminId = UUID.randomUUID();
        JsonNode nuevo = ok(llamar(put(ruta), admin(adminId), datos("maxProductos", 10, "maxUnidades", 50, "maxFotos", 5, "maxZonas", null)), 200);
        assertThat(nuevo.get("maxProductos").asInt()).isEqualTo(10);
        assertThat(nuevo.get("maxZonas").isNull()).isTrue();
        JsonNode cambiado = ok(llamar(put(ruta), admin(adminId), datos("maxProductos", 20, "maxUnidades", 50, "maxFotos", 5, "maxZonas", 2, "version", nuevo.get("version").asLong())), 200);
        assertThat(cambiado.get("maxProductos").asInt()).isEqualTo(20);
        assertThat(cambiado.get("version").asLong()).isGreaterThan(nuevo.get("version").asLong());
        // Auditoría: dos filas con antes y después; la primera sin antes.
        assertThat(EscenarioDeApi.textos(BASE, """
                SELECT coalesce(datos_antes->>'maxProductos', 'sin') || '>' || (datos_despues->>'maxProductos')
                FROM catalogo.auditoria WHERE accion = 'FIJAR_LIMITES_DE_PLAN' AND negocio_id = '%s' AND resultado = 'ok' ORDER BY creado_en
                """.formatted(negocio))).containsExactly("sin>10", "10>20");
        assertThat(unaFila("SELECT usuario_id::text FROM catalogo.auditoria WHERE accion = 'FIJAR_LIMITES_DE_PLAN' AND negocio_id = '%s' LIMIT 1".formatted(negocio))).isEqualTo(adminId.toString());
        // Versión vieja: 409.
        assertThat(codigo(llamar(put(ruta), admin(adminId), datos("maxProductos", 1, "maxUnidades", 1, "maxFotos", 1, "maxZonas", 1, "version", nuevo.get("version").asLong())), 409)).isEqualTo("VERSION_DESACTUALIZADA");
        // Sin sesión, no admin, sin segundo paso: 401/403 sin tocar nada.
        assertThat(llamar(put(ruta), null, datos("maxProductos", 1, "maxUnidades", 1, "maxFotos", 1, "maxZonas", 1)).getResponse().getStatus()).isEqualTo(401);
        assertThat(llamar(put(ruta), dueno(negocio), datos("maxProductos", 99, "maxUnidades", 99, "maxFotos", 99, "maxZonas", 99)).getResponse().getStatus()).isEqualTo(403);
        assertThat(llamar(put(ruta), bearer(c -> c.claim("amr", List.of("pwd")), UUID.randomUUID(), "admin"),
                datos("maxProductos", 99, "maxUnidades", 99, "maxFotos", 99, "maxZonas", 99)).getResponse().getStatus()).isEqualTo(403);
        assertThat(unaFila("SELECT max_productos::text FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo("20");
        // Valores negativos, decimales, texto o grandes: 400.
        for (String valor : List.of("-1", "1.5", "\"diez\"", "99999999999", "1e999", "true")) {
            String cuerpo = "{\"maxProductos\":%s,\"maxUnidades\":1,\"maxFotos\":1,\"maxZonas\":1}".formatted(valor);
            assertThat(llamar(put(ruta), admin(), cuerpo).getResponse().getStatus()).as(valor).isEqualTo(400);
        }
        assertThat(unaFila("SELECT max_productos::text FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo("20");
        // Un negocio que no existe: 404; el admin que es dueño de ese negocio: 403 NEGOCIO_PROPIO.
        assertThat(llamar(put("%s/%s/limites-de-plan".formatted(ADMIN, UUID.randomUUID())), admin(),
                datos("maxProductos", 1, "maxUnidades", 1, "maxFotos", 1, "maxZonas", 1)).getResponse().getStatus()).isEqualTo(404);
        UUID duenoId = UUID.fromString(unaFila("SELECT usuario_dueno_id::text FROM catalogo.negocio WHERE id = '%s'".formatted(negocio)));
        assertThat(codigo(llamar(put(ruta), admin(duenoId), datos("maxProductos", 1000, "maxUnidades", 1000, "maxFotos", 1000, "maxZonas", 1000)), 403)).isEqualTo("NEGOCIO_PROPIO");
        assertThat(unaFila("SELECT max_productos::text FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo("20");
        // El límite fijado por el admin rige de inmediato.
        ok(llamar(put(ruta), admin(), datos("maxProductos", 1, "maxUnidades", null, "maxFotos", null, "maxZonas", null, "version", cambiado.get("version").asLong())), 200);
        crearProducto(negocio, datos("nombre", "Único"));
        assertThat(codigo(llamar(post(productos(negocio)), dueno(negocio), datos("nombre", "Segundo")), 409)).isEqualTo("LIMITE_DE_PLAN");
    }

    // ---------------------------------------------------- P15 · P16 · P17 · P18

    @Test
    void p15_p16_el_stock_nunca_es_negativo_exige_motivo_y_no_baja_de_lo_reservado() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crearProducto(negocio, datos("nombre", "Con stock", "articulos", List.of(articulo(sku(), 5, 5))));
        String aid = p.get("articulos").path(0).get("id").asText();
        String ruta = articuloRuta(negocio, aid) + "/stock";
        for (String stock : List.of("-1", "5.5", "\"cinco\"", "null", "1e999", "99999999999")) {
            String cuerpo = "{\"stock\":%s,\"motivo\":\"Conteo\",\"version\":0}".formatted(stock);
            assertThat(llamar(put(ruta), dueno(negocio), cuerpo).getResponse().getStatus()).as(stock).isEqualTo(400);
        }
        for (String sinMotivo : List.of("{\"stock\":4,\"version\":0}", "{\"stock\":4,\"motivo\":\"  \",\"version\":0}", "{\"stock\":4,\"motivo\":null,\"version\":0}")) {
            assertThat(llamar(put(ruta), dueno(negocio), sinMotivo).getResponse().getStatus()).as(sinMotivo).isEqualTo(400);
        }
        // La versión es obligatoria.
        assertThat(llamar(put(ruta), dueno(negocio), datos("stock", 4, "motivo", "Conteo")).getResponse().getStatus()).isEqualTo(400);
        assertThat(unaFila("SELECT stock::text FROM catalogo.articulo WHERE id = '%s'".formatted(aid))).isEqualTo("5");
        assertThat(cuantos("SELECT count(*) FROM catalogo.auditoria WHERE accion = 'AJUSTAR_STOCK' AND resultado = 'ok' AND negocio_id = '%s'".formatted(negocio))).isZero();
        // Lo reservado no se toca ni se baja: el cuerpo no puede traerlo.
        EscenarioDeApi.ejecutar(BASE, "SELECT set_config('app.servicio', 'true', false); UPDATE catalogo.articulo SET stock_reservado = 3 WHERE id = '%s'".formatted(aid));
        assertThat(codigo(llamar(put(ruta), dueno(negocio), datos("stock", 2, "motivo", "Conteo", "version", 0)), 409)).isEqualTo("STOCK_POR_DEBAJO_DE_LO_RESERVADO");
        JsonNode bien = ok(llamar(put(ruta), dueno(negocio), datos("stock", 3, "motivo", "Conteo", "version", 0, "stockReservado", 0, "stock_reservado", 0)), 200);
        assertThat(bien.get("stock").asInt()).isEqualTo(3);
        assertThat(bien.get("stockReservado").asInt()).isEqualTo(3);
        assertThat(bien.get("version").asLong()).isEqualTo(1);
        assertThat(unaFila("SELECT stock_reservado::text FROM catalogo.articulo WHERE id = '%s'".formatted(aid))).isEqualTo("3");
        // Auditoría con antes, después y motivo.
        assertThat(unaFila("""
                SELECT (datos_antes->>'stock') || '>' || (datos_despues->>'stock') || ' ' || (datos_despues->>'motivo')
                FROM catalogo.auditoria WHERE accion = 'AJUSTAR_STOCK' AND resultado = 'ok' AND negocio_id = '%s'
                """.formatted(negocio))).isEqualTo("5>3 Conteo");
    }

    @Test
    void p17_dos_ajustes_a_la_vez_con_la_misma_version_uno_gana_y_el_resto_recibe_409() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crearProducto(negocio, datos("nombre", "Concurrente", "articulos", List.of(articulo(sku(), 5, 10))));
        String aid = p.get("articulos").path(0).get("id").asText();
        String token = dueno(negocio);
        int hilos = 8;
        CountDownLatch listos = new CountDownLatch(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        try {
            List<Future<Integer>> futuros = new ArrayList<>();
            for (int i = 0; i < hilos; i++) {
                int nuevoStock = 20 + i;
                futuros.add(pool.submit(() -> {
                    listos.countDown();
                    salida.await();
                    return llamar(put(articuloRuta(negocio, aid) + "/stock"), token,
                            datos("stock", nuevoStock, "motivo", "Carrera", "version", 0)).getResponse().getStatus();
                }));
            }
            listos.await();
            salida.countDown();
            List<Integer> estados = new ArrayList<>();
            for (Future<Integer> f : futuros) {
                estados.add(f.get());
            }
            assertThat(estados.stream().filter(e -> e == 200)).hasSize(1);
            assertThat(estados.stream().filter(e -> e == 409)).hasSize(hilos - 1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(unaFila("SELECT version::text FROM catalogo.articulo WHERE id = '%s'".formatted(aid))).isEqualTo("1");
        assertThat(cuantos("SELECT count(*) FROM catalogo.auditoria WHERE accion = 'AJUSTAR_STOCK' AND resultado = 'ok' AND negocio_id = '%s'".formatted(negocio))).isEqualTo(1);
        // Con la versión correcta el siguiente sí pasa.
        ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), token, datos("stock", 1, "motivo", "Después", "version", 1)), 200);
    }

    @Test
    void p18_agotado_lo_calcula_el_sistema_y_el_negocio_no_lo_marca() throws Exception {
        UUID negocio = negocio();
        JsonNode p = productoPublicado(negocio, 2);
        String pid = p.get("id").asText();
        String aid = p.get("articulos").path(0).get("id").asText();
        assertThat(p.get("estado").asText()).isEqualTo("ACTIVO");
        ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 0, "motivo", "Se vendió todo", "version", 0)), 200);
        assertThat(detalle(negocio, pid).get("estado").asText()).isEqualTo("AGOTADO");
        ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 4, "motivo", "Llegó surtido", "version", 1)), 200);
        assertThat(detalle(negocio, pid).get("estado").asText()).isEqualTo("ACTIVO");
        // Un artículo nuevo con stock en un producto AGOTADO lo vuelve a ACTIVO.
        ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 0, "motivo", "Conteo", "version", 2)), 200);
        assertThat(detalle(negocio, pid).get("estado").asText()).isEqualTo("AGOTADO");
        ok(llamar(post(productoRuta(negocio, pid) + "/articulos"), dueno(negocio), articulo(sku(), 7, 1)), 201);
        assertThat(detalle(negocio, pid).get("estado").asText()).isEqualTo("ACTIVO");
        // El dueño no puede marcarlo: ni por el cuerpo ni por una ruta.
        ok(llamar(put(productoRuta(negocio, pid)), dueno(negocio), datos("estado", "AGOTADO", "nombre", "Renombrado")), 200);
        assertThat(detalle(negocio, pid).get("estado").asText()).isEqualTo("ACTIVO");
        // Pausado sin stock vuelve como AGOTADO, no como ACTIVO.
        ok(llamar(post(productoRuta(negocio, pid) + "/pausar"), dueno(negocio), null), 200);
        EscenarioDeApi.ejecutar(BASE, "SELECT set_config('app.servicio', 'true', false); UPDATE catalogo.articulo SET stock = 0, stock_reservado = 0 WHERE producto_id = '%s'".formatted(pid));
        assertThat(ok(llamar(post(productoRuta(negocio, pid) + "/reactivar"), dueno(negocio), null), 200).get("estado").asText()).isEqualTo("AGOTADO");
        assertThat(llamar(post(productoRuta(negocio, pid) + "/agotar"), dueno(negocio), null).getResponse().getStatus()).isIn(404, 405);
    }

    // ------------------------------------------------------- P19 · P20 · P29

    @Test
    void p19_no_existe_el_delete_y_pausar_conserva_todo() throws Exception {
        UUID negocio = negocio();
        JsonNode p = productoPublicado(negocio, 3);
        String pid = p.get("id").asText();
        String aid = p.get("articulos").path(0).get("id").asText();
        for (String ruta : List.of(productoRuta(negocio, pid), articuloRuta(negocio, aid), productos(negocio))) {
            assertThat(llamar(delete(ruta), dueno(negocio), null).getResponse().getStatus()).as(ruta).isIn(404, 405);
        }
        JsonNode pausado = ok(llamar(post(productoRuta(negocio, pid) + "/pausar"), dueno(negocio), null), 200);
        assertThat(pausado.get("estado").asText()).isEqualTo("PAUSADO");
        assertThat(pausado.get("articulos")).hasSize(1);
        assertThat(cuantos("SELECT count(*) FROM catalogo.articulo WHERE id = '%s' AND stock = 3".formatted(aid))).isEqualTo(1);
        assertThat(ok(llamar(post(productoRuta(negocio, pid) + "/reactivar"), dueno(negocio), null), 200).get("estado").asText()).isEqualTo("ACTIVO");
        // La aplicación no tiene permiso de DELETE sobre las tablas nuevas.
        assertThat(cuantos("""
                SELECT count(*) FROM information_schema.role_table_grants
                WHERE table_schema = 'catalogo' AND table_name IN ('producto','articulo','valor_atributo','limite_de_plan_negocio')
                  AND privilege_type IN ('DELETE','TRUNCATE') AND grantee = 'catalogo_aplicacion'
                """)).isZero();
    }

    @Test
    void p29_las_transiciones_no_permitidas_son_409_y_el_estado_no_cambia() throws Exception {
        UUID negocio = negocio();
        JsonNode borrador = crearProducto(negocio, fichaCompleta("Borrador", List.of(articulo(sku(), 5, 2))));
        String b = productoRuta(negocio, borrador.get("id").asText());
        assertThat(codigo(llamar(post(b + "/pausar"), dueno(negocio), null), 409)).isEqualTo("TRANSICION_DE_PRODUCTO_INVALIDA");
        assertThat(codigo(llamar(post(b + "/reactivar"), dueno(negocio), null), 409)).isEqualTo("TRANSICION_DE_PRODUCTO_INVALIDA");
        ok(llamar(post(b + "/publicar"), dueno(negocio), null), 200);
        assertThat(codigo(llamar(post(b + "/publicar"), dueno(negocio), null), 409)).isEqualTo("TRANSICION_DE_PRODUCTO_INVALIDA");
        assertThat(codigo(llamar(post(b + "/reactivar"), dueno(negocio), null), 409)).isEqualTo("TRANSICION_DE_PRODUCTO_INVALIDA");
        ok(llamar(post(b + "/pausar"), dueno(negocio), null), 200);
        assertThat(codigo(llamar(post(b + "/pausar"), dueno(negocio), null), 409)).isEqualTo("TRANSICION_DE_PRODUCTO_INVALIDA");
        assertThat(codigo(llamar(post(b + "/publicar"), dueno(negocio), null), 409)).isEqualTo("TRANSICION_DE_PRODUCTO_INVALIDA");
        // Nunca se vuelve a BORRADOR: ni por el cuerpo ni directo en la base (el disparador lo impide).
        ok(llamar(put(b), dueno(negocio), datos("estado", "BORRADOR")), 200);
        assertThat(detalle(negocio, borrador.get("id").asText()).get("estado").asText()).isEqualTo("PAUSADO");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> EscenarioDeApi.ejecutar(BASE,
                "UPDATE catalogo.producto SET estado = 'BORRADOR' WHERE id = '%s'".formatted(borrador.get("id").asText())))
                .hasMessageContaining("Transicion de estado");
    }

    @Test
    void p20_un_cambio_de_precio_queda_en_la_auditoria_con_el_antes_y_el_despues() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crearProducto(negocio, datos("nombre", "Precio", "articulos", List.of(articulo(sku(), "25.50", 1))));
        String aid = p.get("articulos").path(0).get("id").asText();
        JsonNode cambiado = ok(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), datos("precio", "30.00", "version", 0)), 200);
        assertThat(cambiado.get("version").asLong()).isEqualTo(1);
        assertThat(unaFila("""
                SELECT (datos_antes->>'precio') || '>' || (datos_despues->>'precio') FROM catalogo.auditoria
                WHERE accion = 'EDITAR_ARTICULO' AND resultado = 'ok' AND entidad_id = '%s'
                """.formatted(aid))).isEqualTo("25.50>30.00");
        // Versión vieja: 409 y el precio no cambia.
        assertThat(codigo(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), datos("precio", "99", "version", 0)), 409)).isEqualTo("VERSION_DESACTUALIZADA");
        assertThat(unaFila("SELECT precio_lista::text FROM catalogo.articulo WHERE id = '%s'".formatted(aid))).isEqualTo("30.00");
    }

    // -------------------------------------------------------------- P21 · P22

    @Test
    void p21_los_campos_que_no_son_del_cuerpo_se_ignoran_estado_negocio_id_reservado_y_fechas() throws Exception {
        UUID negocio = negocio();
        UUID otro = negocio();
        UUID idAjeno = UUID.randomUUID();
        Map<String, Object> art = articulo(sku(), 5, 2);
        art.put("stockReservado", 99);
        art.put("stock_reservado", 99);
        art.put("negocioId", otro.toString());
        art.put("id", idAjeno.toString());
        art.put("version", 77);
        art.put("moneda", "USD");
        art.put("creadoEn", "2000-01-01T00:00:00Z");
        Map<String, Object> cuerpo = datos("nombre", "Masivo", "estado", "ACTIVO", "negocioId", otro.toString(), "negocio_id", otro.toString(),
                "id", idAjeno.toString(), "creadoEn", "2000-01-01T00:00:00Z", "version", 55, "articulos", List.of(art));
        JsonNode p = ok(llamar(post(productos(negocio)), dueno(negocio), cuerpo), 201);
        assertThat(p.get("estado").asText()).isEqualTo("BORRADOR");
        assertThat(p.get("negocioId").asText()).isEqualTo(negocio.toString());
        assertThat(p.get("id").asText()).isNotEqualTo(idAjeno.toString());
        assertThat(p.get("creadoEn").asText()).doesNotStartWith("2000");
        assertThat(p.get("version").asLong()).isZero();
        JsonNode a = p.get("articulos").path(0);
        assertThat(a.get("stockReservado").asInt()).isZero();
        assertThat(a.get("moneda").asText()).isEqualTo("MXN");
        assertThat(a.get("id").asText()).isNotEqualTo(idAjeno.toString());
        assertThat(cuantos("SELECT count(*) FROM catalogo.articulo WHERE negocio_id = '%s'".formatted(otro))).isZero();
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(otro))).isZero();
        // Al editar: el estado, el negocio y el id se ignoran.
        ok(llamar(put(productoRuta(negocio, p.get("id").asText())), dueno(negocio),
                datos("estado", "ACTIVO", "negocioId", otro.toString(), "id", idAjeno.toString(), "nombre", "Editado")), 200);
        assertThat(unaFila("SELECT estado || ' ' || negocio_id::text FROM catalogo.producto WHERE id = '%s'".formatted(p.get("id").asText())))
                .isEqualTo("BORRADOR %s".formatted(negocio));
        // Al editar el artículo: el stock y lo reservado no se cambian por esa ruta.
        String aid = a.get("id").asText();
        ok(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), datos("stock", 500, "stockReservado", 1, "negocioId", otro.toString(), "nombre", "Nuevo nombre")), 200);
        assertThat(unaFila("SELECT stock || '/' || stock_reservado FROM catalogo.articulo WHERE id = '%s'".formatted(aid))).isEqualTo("2/0");
    }

    @Test
    void p22_el_costo_no_aparece_en_ninguna_respuesta_ni_en_el_log_ni_en_la_auditoria_en_claro(CapturedOutput salida) throws Exception {
        UUID negocio = negocio();
        String secreto = "777.77";
        Map<String, Object> art = articulo(sku(), 50, 5);
        art.put("costo", secreto);
        List<String> respuestas = new ArrayList<>();
        JsonNode p = ok(llamar(post(productos(negocio)), dueno(negocio), fichaCompleta("Con precio privado", List.of(art))), 201);
        respuestas.add(p.toString());
        String pid = p.get("id").asText();
        String aid = p.get("articulos").path(0).get("id").asText();
        Map<String, Object> otro = articulo(sku(), 60, 1);
        otro.put("costo", "888.88");
        respuestas.add(ok(llamar(post(productoRuta(negocio, pid) + "/articulos"), dueno(negocio), otro), 201).toString());
        respuestas.add(ok(llamar(put(articuloRuta(negocio, aid)), dueno(negocio), datos("costo", "999.99", "precio", 55)), 200).toString());
        respuestas.add(ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 6, "motivo", "Conteo", "version", 1)), 200).toString());
        respuestas.add(ok(llamar(put(productoRuta(negocio, pid)), dueno(negocio), datos("nombre", "Con precio privado 2")), 200).toString());
        respuestas.add(ok(llamar(post(productoRuta(negocio, pid) + "/publicar"), dueno(negocio), null), 200).toString());
        respuestas.add(ok(llamar(post(productoRuta(negocio, pid) + "/pausar"), dueno(negocio), null), 200).toString());
        respuestas.add(ok(llamar(post(productoRuta(negocio, pid) + "/reactivar"), dueno(negocio), null), 200).toString());
        respuestas.add(detalle(negocio, pid).toString());
        respuestas.add(ok(llamar(get(productos(negocio)), dueno(negocio), null), 200).toString());
        respuestas.add(ok(llamar(get(productos(negocio)), empleado(negocio), null), 200).toString());
        for (String r : respuestas) {
            assertThat(r).doesNotContainIgnoringCase("costo").doesNotContain("777.77").doesNotContain("888.88").doesNotContain("999.99");
        }
        // Se guardó (no es que se perdiera), pero en la auditoría solo hay [OCULTO] y en el log nada.
        assertThat(unaFila("SELECT costo::text FROM catalogo.articulo WHERE id = '%s'".formatted(aid))).isEqualTo("999.99");
        String auditoria = String.join("|", EscenarioDeApi.textos(BASE, """
                SELECT coalesce(datos_antes::text, '') || coalesce(datos_despues::text, '') FROM catalogo.auditoria WHERE negocio_id = '%s'
                """.formatted(negocio)));
        assertThat(auditoria).contains("[OCULTO]").doesNotContain("777.77").doesNotContain("888.88").doesNotContain("999.99");
        assertThat(salida.getAll()).doesNotContain("777.77").doesNotContain("888.88").doesNotContain("999.99");
    }

    // -------------------------------------------------------------------- P23

    @Test
    void p23_cada_negocio_lista_solo_lo_suyo_y_un_producto_ajeno_es_404_en_la_ruta_propia() throws Exception {
        UUID a = negocio();
        UUID b = negocio();
        JsonNode pa = crearProducto(a, datos("nombre", "De A", "articulos", List.of(articulo(sku(), 5, 1))));
        JsonNode pb = crearProducto(b, datos("nombre", "De B", "articulos", List.of(articulo(sku(), 5, 1))));
        JsonNode listaA = ok(llamar(get(productos(a)), dueno(a), null), 200);
        assertThat(listaA.get("productos")).hasSize(1);
        assertThat(listaA.get("productos").path(0).get("nombre").asText()).isEqualTo("De A");
        assertThat(listaA.get("contador").get("productos").asInt()).isEqualTo(1);
        assertThat(codigo(llamar(get(productoRuta(a, pb.get("id").asText())), dueno(a), null), 404)).isEqualTo("PRODUCTO_NO_ENCONTRADO");
        assertThat(codigo(llamar(put(productoRuta(a, pb.get("id").asText())), dueno(a), datos("nombre", "Robado")), 404)).isEqualTo("PRODUCTO_NO_ENCONTRADO");
        assertThat(codigo(llamar(post(productoRuta(a, pb.get("id").asText()) + "/pausar"), dueno(a), null), 404)).isEqualTo("PRODUCTO_NO_ENCONTRADO");
        assertThat(codigo(llamar(post(productoRuta(a, pb.get("id").asText()) + "/articulos"), dueno(a), articulo(sku(), 5, 1)), 404)).isEqualTo("PRODUCTO_NO_ENCONTRADO");
        String articuloDeB = pb.get("articulos").path(0).get("id").asText();
        assertThat(codigo(llamar(put(articuloRuta(a, articuloDeB)), dueno(a), datos("nombre", "Robado")), 404)).isEqualTo("ARTICULO_NO_ENCONTRADO");
        assertThat(codigo(llamar(put(articuloRuta(a, articuloDeB) + "/stock"), dueno(a), datos("stock", 9, "motivo", "x", "version", 0)), 404)).isEqualTo("ARTICULO_NO_ENCONTRADO");
        // La ruta del negocio ajeno: 403 igual que si no existiera.
        assertThat(codigo(llamar(get(productos(b)), dueno(a), null), 403)).isEqualTo("SIN_PERMISO");
        assertThat(unaFila("SELECT nombre FROM catalogo.producto WHERE id = '%s'".formatted(pb.get("id").asText()))).isEqualTo("De B");
        assertThat(unaFila("SELECT nombre_articulo FROM catalogo.articulo WHERE id = '%s'".formatted(articuloDeB))).startsWith("Bolsa");
        assertThat(pa.get("id")).isNotNull();
        // La RLS está forzada en las tablas nuevas, y la aplicación no es dueña ni superusuaria.
        assertThat(cuantos("""
                SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = 'catalogo' AND c.relname IN ('producto','articulo','valor_atributo','limite_de_plan_negocio')
                  AND c.relrowsecurity AND c.relforcerowsecurity
                """)).isEqualTo(4);
    }

    // -------------------------------------------------------------------- P24

    @Test
    void p24_textos_con_nul_control_invisibles_mezcla_de_alfabetos_o_larguisimos_son_400_sin_pila(CapturedOutput salida) throws Exception {
        UUID negocio = negocio();
        String largo = "a".repeat(201);
        List<String> malos = List.of("Pan\\u0000", "Pan\\u0007", "Pan\\u200b", "Pan\\u202e", "\\u00ad", "P\\u0430n", "  ", "", largo, "Pan\\ncon salto");
        for (String malo : malos) {
            assertThat(llamar(post(productos(negocio)), dueno(negocio), "{\"nombre\":\"%s\"}".formatted(malo)).getResponse().getStatus()).as("nombre %s", malo).isEqualTo(400);
            String art = "{\"nombre\":\"Ok\",\"articulos\":[{\"sku\":\"%s\",\"nombre\":\"A\",\"precio\":5,\"stock\":1,\"unidadVenta\":\"pieza\"}]}";
            assertThat(llamar(post(productos(negocio)), dueno(negocio), art.formatted(malo)).getResponse().getStatus()).as("sku %s", malo).isEqualTo(400);
            String unidad = "{\"nombre\":\"Ok\",\"articulos\":[{\"sku\":\"S-1\",\"nombre\":\"A\",\"precio\":5,\"stock\":1,\"unidadVenta\":\"%s\"}]}";
            assertThat(llamar(post(productos(negocio)), dueno(negocio), unidad.formatted(malo)).getResponse().getStatus()).as("unidad %s", malo).isEqualTo(400);
        }
        for (String mala : List.of("Hola\\u0000", "Hola\\u0007", "x".repeat(2001))) {
            assertThat(llamar(post(productos(negocio)), dueno(negocio), "{\"nombre\":\"Ok\",\"descripcion\":\"%s\"}".formatted(mala)).getResponse().getStatus()).as("descripcion").isEqualTo(400);
        }
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isZero();
        // Una descripción con saltos de línea legítimos sí se acepta.
        assertThat(llamar(post(productos(negocio)), dueno(negocio), "{\"nombre\":\"Ok\",\"descripcion\":\"Línea 1\\nLínea 2\"}").getResponse().getStatus()).isEqualTo(201);
        // Un JSON roto o de tipo equivocado es 400 y no deja pila en el log.
        assertThat(llamar(post(productos(negocio)), dueno(negocio), "{\"nombre\":").getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(post(productos(negocio)), dueno(negocio), "{\"nombre\":\"Ok\",\"articulos\":\"no es lista\"}").getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(post(productos(negocio)), dueno(negocio), "{\"nombre\":\"Ok\",\"articulos\":[null]}").getResponse().getStatus()).isEqualTo(400);
        assertThat(salida.getAll()).doesNotContain("\tat mx.rutaluvianos").doesNotContain("\tat org.springframework");
    }

    // -------------------------------------------------------------------- P25

    @Test
    void p25_el_sku_se_repite_en_otro_negocio_pero_no_en_el_mismo_ni_cambiando_mayusculas() throws Exception {
        UUID a = negocio();
        UUID b = negocio();
        JsonNode p = crearProducto(a, datos("nombre", "Con SKU", "articulos", List.of(articulo("ABC-1", 5, 1))));
        assertThat(codigo(llamar(post(productos(a)), dueno(a), datos("nombre", "Otro", "articulos", List.of(articulo("ABC-1", 5, 1)))), 409)).isEqualTo("SKU_REPETIDO");
        assertThat(codigo(llamar(post(productos(a)), dueno(a), datos("nombre", "Otro", "articulos", List.of(articulo("abc-1", 5, 1)))), 409)).isEqualTo("SKU_REPETIDO");
        assertThat(codigo(llamar(post(productoRuta(a, p.get("id").asText()) + "/articulos"), dueno(a), articulo("Abc-1", 5, 1)), 409)).isEqualTo("SKU_REPETIDO");
        assertThat(codigo(llamar(post(productos(a)), dueno(a), datos("nombre", "Doble", "articulos", List.of(articulo("X-1", 5, 1), articulo("x-1", 5, 1)))), 409)).isEqualTo("SKU_REPETIDO");
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(a))).isEqualTo(1);
        // En otro negocio sí se permite.
        ok(llamar(post(productos(b)), dueno(b), datos("nombre", "Mismo SKU", "articulos", List.of(articulo("ABC-1", 5, 1)))), 201);
        // Editar el SKU a uno que ya existe: 409; al suyo mismo, no es conflicto.
        String segundo = ok(llamar(post(productoRuta(a, p.get("id").asText()) + "/articulos"), dueno(a), articulo("ABC-2", 5, 1)), 201).get("id").asText();
        assertThat(codigo(llamar(put(articuloRuta(a, segundo)), dueno(a), datos("sku", "abc-1")), 409)).isEqualTo("SKU_REPETIDO");
        ok(llamar(put(articuloRuta(a, segundo)), dueno(a), datos("sku", "ABC-2", "nombre", "Renombrado")), 200);
        // La base también lo impide (índice único), aunque el código se equivocara.
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> EscenarioDeApi.ejecutar(BASE, """
                INSERT INTO catalogo.articulo (id, negocio_id, producto_id, sku, sku_clave, nombre_articulo, precio_lista, unidad_venta, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), '%s', '%s', 'ABC-1', 'abc-1', 'x', 1, 'pieza', now(), now())
                """.formatted(a, p.get("id").asText()))).hasMessageContaining("uq_articulo_sku");
    }

    // ------------------------------------------------------- edición y listado

    @Test
    void editar_un_producto_cambia_lo_que_se_manda_respeta_la_version_y_deja_rastro() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crearProducto(negocio, datos("nombre", "Viejo", "descripcion", "Algo", "esFragil", true));
        String ruta = productoRuta(negocio, p.get("id").asText());
        JsonNode e = ok(llamar(put(ruta), dueno(negocio), datos("nombre", "Nuevo", "pesoKg", 2.345, "altoCm", 10.5, "version", 0)), 200);
        assertThat(e.get("nombre").asText()).isEqualTo("Nuevo");
        assertThat(e.get("descripcion").asText()).isEqualTo("Algo");
        assertThat(e.get("esFragil").asBoolean()).isTrue();
        assertThat(e.get("version").asLong()).isEqualTo(1);
        assertThat(unaFila("SELECT peso_kg::text || ' ' || alto_cm::text FROM catalogo.producto WHERE id = '%s'".formatted(p.get("id").asText()))).isEqualTo("2.345 10.50");
        assertThat(codigo(llamar(put(ruta), dueno(negocio), datos("nombre", "Otro", "version", 0)), 409)).isEqualTo("VERSION_DESACTUALIZADA");
        for (Object malo : List.of(0, -1, "\"x\"", 100000)) {
            assertThat(llamar(put(ruta), dueno(negocio), "{\"pesoKg\":%s}".formatted(malo)).getResponse().getStatus()).as("peso %s", malo).isEqualTo(400);
        }
        assertThat(llamar(put(ruta), dueno(negocio), datos("altoCm", 0)).getResponse().getStatus()).isEqualTo(400);
        assertThat(llamar(put(ruta), dueno(negocio), datos("pesoKg", 1.2345)).getResponse().getStatus()).isEqualTo(400);
        assertThat(unaFila("SELECT accion || ':' || (datos_antes->>'nombre') || '>' || (datos_despues->>'nombre') FROM catalogo.auditoria WHERE accion = 'EDITAR_PRODUCTO' AND resultado = 'ok' AND entidad_id = '%s'".formatted(p.get("id").asText())))
                .isEqualTo("EDITAR_PRODUCTO:Viejo>Nuevo");
        assertThat(codigo(llamar(put(productoRuta(negocio, UUID.randomUUID().toString())), dueno(negocio), datos("nombre", "x")), 404)).isEqualTo("PRODUCTO_NO_ENCONTRADO");
    }

    @Test
    void el_listado_sale_en_pocas_consultas_sin_una_por_producto() throws Exception {
        UUID negocio = negocio(40, null);
        for (int i = 0; i < 6; i++) {
            crearProducto(negocio, datos("nombre", "P%d".formatted(i), "articulos", List.of(articulo(sku(), 5, 1), articulo(sku(), 6, 2))));
        }
        var estadisticas = fabrica.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        String token = dueno(negocio);
        long antes = estadisticas.getPrepareStatementCount();
        JsonNode lista = ok(llamar(get(productos(negocio)), token, null), 200);
        long consultas = estadisticas.getPrepareStatementCount() - antes;
        assertThat(lista.get("productos")).hasSize(6);
        assertThat(lista.get("productos").path(0).get("articulos")).hasSize(2);
        assertThat(lista.get("contador").get("productos").asInt()).isEqualTo(6);
        assertThat(lista.get("contador").get("unidades").asInt()).isEqualTo(18);
        assertThat(lista.get("contador").get("limiteProductos").asInt()).isEqualTo(40);
        assertThat(consultas).as("productos + artículos + contador (más la que fija el negocio activo)").isLessThanOrEqualTo(4);
    }

    @Test
    void p10_varias_altas_a_la_vez_nunca_pasan_del_limite_de_productos_ni_de_unidades() throws Exception {
        UUID negocio = negocio(3, 5);
        String token = dueno(negocio);
        int hilos = 8;
        CountDownLatch listos = new CountDownLatch(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        try {
            List<Future<Integer>> futuros = new ArrayList<>();
            for (int i = 0; i < hilos; i++) {
                String nombre = "Carrera %d".formatted(i);
                String sku = sku();
                futuros.add(pool.submit(() -> {
                    listos.countDown();
                    salida.await();
                    return llamar(post(productos(negocio)), token,
                            datos("nombre", nombre, "articulos", List.of(articulo(sku, 5, 2)))).getResponse().getStatus();
                }));
            }
            listos.await();
            salida.countDown();
            List<Integer> estados = new ArrayList<>();
            for (Future<Integer> f : futuros) {
                estados.add(f.get());
            }
            // 5 unidades de tope con 2 por producto: caben 2 productos (4 unidades); el tercero (6) ya no, y hay 3 de tope de productos.
            assertThat(estados.stream().filter(e -> e == 201)).hasSize(2);
            assertThat(estados.stream().filter(e -> e == 409)).hasSize(hilos - 2);
        } finally {
            pool.shutdownNow();
        }
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(2);
        assertThat(cuantos("SELECT coalesce(sum(stock), 0) FROM catalogo.articulo WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(4);
    }

    @Test
    void p10_varias_altas_a_la_vez_sin_stock_respetan_el_limite_de_productos() throws Exception {
        UUID negocio = negocio(3, null);
        String token = dueno(negocio);
        int hilos = 8;
        CountDownLatch listos = new CountDownLatch(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        try {
            List<Future<Integer>> futuros = new ArrayList<>();
            for (int i = 0; i < hilos; i++) {
                String nombre = "Carrera %d".formatted(i);
                futuros.add(pool.submit(() -> {
                    listos.countDown();
                    salida.await();
                    return llamar(post(productos(negocio)), token, datos("nombre", nombre)).getResponse().getStatus();
                }));
            }
            listos.await();
            salida.countDown();
            List<Integer> estados = new ArrayList<>();
            for (Future<Integer> f : futuros) {
                estados.add(f.get());
            }
            assertThat(estados.stream().filter(e -> e == 201)).hasSize(3);
            assertThat(estados.stream().filter(e -> e == 409)).hasSize(hilos - 3);
        } finally {
            pool.shutdownNow();
        }
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(3);
    }
}
