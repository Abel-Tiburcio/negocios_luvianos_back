package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.concurrent.*;
import java.sql.Connection;
import java.sql.Statement;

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
 * Lo que dejó la segunda revisión del paso 4: el estado del producto antes y después en la auditoría y la versión que sube cuando
 * el sistema lo mueve (N1, J32), límites del plan a la vez sobre un negocio sin fila (N3), altas simultáneas contra el límite de
 * unidades (J18), unidades reservadas (J23) y el candado del disparador de disponibilidad (N4).
 *
 * <p><b>Regla elegida para J23 (docs/88 §3, decisión 8):</b> las unidades del plan son la SUMA DE {@code stock}; las reservadas
 * siguen contando porque siguen siendo del negocio hasta que se venden. Los documentos no dicen otra cosa: queda como duda.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
class ProductosRonda2ApiTest {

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

    private String estadoAuditado(UUID negocio, String accion, String lado) {
        return unaFila("""
                SELECT coalesce(datos_%s->>'estadoDelProducto', 'null') FROM catalogo.auditoria
                WHERE accion = '%s' AND resultado = 'ok' AND negocio_id = '%s' ORDER BY creado_en DESC, id DESC LIMIT 1
                """.formatted(lado, accion, negocio));
    }

    private long versionDelProducto(String id) {
        return Long.parseLong(unaFila("SELECT version::text FROM catalogo.producto WHERE id = '%s'".formatted(id)));
    }

    // ------------------------------------------------------------------ N1 · J32

    @Test
    void n1_ajustar_stock_audita_el_estado_de_antes_y_de_despues_y_sube_la_version_del_producto_en_los_dos_sentidos() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crear(negocio, ficha(categoria("ABIERTA"), List.of(articulo(skuAleatorio(), 2))));
        String id = p.get("id").asText();
        String aid = p.get("articulos").path(0).get("id").asText();
        publicar(negocio, id);
        long v0 = versionDelProducto(id);
        // ACTIVO -> AGOTADO
        ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 0, "motivo", "Se acabó", "version", 0)), 200);
        assertThat(unaFila("SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(id))).isEqualTo("AGOTADO");
        assertThat(estadoAuditado(negocio, "AJUSTAR_STOCK", "antes")).isEqualTo("ACTIVO");
        assertThat(estadoAuditado(negocio, "AJUSTAR_STOCK", "despues")).isEqualTo("AGOTADO");
        assertThat(versionDelProducto(id)).as("el cambio de estado sube la version").isEqualTo(v0 + 1);
        // Quien leyo el producto antes se entera: su version ya no sirve.
        assertThat(codigo(llamar(post(productoRuta(negocio, id) + "/pausar"), dueno(negocio), datos("version", v0)), 409))
                .isEqualTo("VERSION_DESACTUALIZADA");
        // AGOTADO -> ACTIVO al subir el stock
        ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 3, "motivo", "Llegó mercancía", "version", 1)), 200);
        assertThat(estadoAuditado(negocio, "AJUSTAR_STOCK", "antes")).isEqualTo("AGOTADO");
        assertThat(estadoAuditado(negocio, "AJUSTAR_STOCK", "despues")).isEqualTo("ACTIVO");
        assertThat(versionDelProducto(id)).isEqualTo(v0 + 2);
        // Un ajuste que no mueve el estado no sube la version del producto.
        ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 4, "motivo", "Conteo", "version", 2)), 200);
        assertThat(versionDelProducto(id)).isEqualTo(v0 + 2);
        assertThat(estadoAuditado(negocio, "AJUSTAR_STOCK", "antes")).isEqualTo("ACTIVO");
        assertThat(estadoAuditado(negocio, "AJUSTAR_STOCK", "despues")).isEqualTo("ACTIVO");
    }

    @Test
    void j32_crear_un_articulo_audita_el_estado_del_producto_antes_y_despues_y_sube_la_version_si_lo_mueve() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crear(negocio, ficha(categoria("ABIERTA"), List.of(articulo(skuAleatorio(), 1))));
        String id = p.get("id").asText();
        String aid = p.get("articulos").path(0).get("id").asText();
        publicar(negocio, id);
        String ruta = productoRuta(negocio, id) + "/articulos";
        // Un articulo sin stock en un producto con stock: nada cambia.
        long v0 = versionDelProducto(id);
        ok(llamar(post(ruta), dueno(negocio), articulo(skuAleatorio(), 0)), 201);
        assertThat(estadoAuditado(negocio, "CREAR_ARTICULO", "antes")).isEqualTo("ACTIVO");
        assertThat(estadoAuditado(negocio, "CREAR_ARTICULO", "despues")).isEqualTo("ACTIVO");
        assertThat(versionDelProducto(id)).isEqualTo(v0);
        // Se agota y llega un articulo con stock: AGOTADO -> ACTIVO.
        ok(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio), datos("stock", 0, "motivo", "Se acabó", "version", 0)), 200);
        long v1 = versionDelProducto(id);
        assertThat(unaFila("SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(id))).isEqualTo("AGOTADO");
        ok(llamar(post(ruta), dueno(negocio), articulo(skuAleatorio(), 5)), 201);
        assertThat(estadoAuditado(negocio, "CREAR_ARTICULO", "antes")).isEqualTo("AGOTADO");
        assertThat(estadoAuditado(negocio, "CREAR_ARTICULO", "despues")).isEqualTo("ACTIVO");
        assertThat(versionDelProducto(id)).isEqualTo(v1 + 1);
        assertThat(unaFila("SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(id))).isEqualTo("ACTIVO");
    }

    // ------------------------------------------------------------------ N3

    @Test
    void n3_seis_limites_a_la_vez_sobre_un_negocio_sin_fila_dejan_una_sola_fila_y_ningun_500() throws Exception {
        UUID negocio = negocio();
        String ruta = "%s/%s/limites-de-plan".formatted(ADMIN, negocio);
        EscenarioDeApi.ejecutar(BASE, "DELETE FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(negocio));
        String token = admin();
        int hilos = 6;
        CountDownLatch listos = new CountDownLatch(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        List<Integer> estados = new java.util.ArrayList<>();
        try {
            List<Future<Integer>> futuros = new java.util.ArrayList<>();
            for (int i = 0; i < hilos; i++) {
                int maximo = 10 + i;
                futuros.add(pool.submit(() -> {
                    listos.countDown();
                    salida.await();
                    return llamar(put(ruta), token, datos("maxProductos", maximo, "maxUnidades", maximo, "maxFotos", 1, "maxZonas", 1))
                            .getResponse().getStatus();
                }));
            }
            listos.await();
            salida.countDown();
            for (Future<Integer> f : futuros) {
                estados.add(f.get(60, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(estados).as("estados %s", estados).doesNotContain(500);
        assertThat(estados.stream().filter(e -> e == 200)).hasSize(1);
        // Quien perdio la carrera no llevaba version y ya hay fila: 400 (falta la version) o 409 (version desfasada), nunca 500.
        assertThat(estados.stream().filter(e -> e != 200)).allMatch(e -> e == 400 || e == 409);
        assertThat(cuantos("SELECT count(*) FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(1);
        assertThat(cuantos("SELECT count(*) FROM catalogo.auditoria WHERE accion = 'FIJAR_LIMITES_DE_PLAN' AND resultado = 'ok' AND negocio_id = '%s'".formatted(negocio))).isEqualTo(1);
    }

    // ------------------------------------------------------------------ J18 · J23

    @Test
    void j18_altas_simultaneas_de_articulos_no_pasan_el_limite_de_unidades() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivoConPlan(BASE, unico("Carrera"), null, 10);
        JsonNode p = crear(negocio, datos("nombre", "Base", "articulos", List.of(articulo(skuAleatorio(), 0))));
        String ruta = productoRuta(negocio, p.get("id").asText()) + "/articulos";
        String token = dueno(negocio);
        int hilos = 8;
        CountDownLatch listos = new CountDownLatch(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        List<Integer> estados = new java.util.ArrayList<>();
        try {
            List<Future<Integer>> futuros = new java.util.ArrayList<>();
            for (int i = 0; i < hilos; i++) {
                String sku = skuAleatorio();
                futuros.add(pool.submit(() -> {
                    listos.countDown();
                    salida.await();
                    return llamar(post(ruta), token, articulo(sku, 4)).getResponse().getStatus();
                }));
            }
            listos.await();
            salida.countDown();
            for (Future<Integer> f : futuros) {
                estados.add(f.get(60, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(estados.stream().filter(e -> e == 201)).as("estados %s", estados).hasSize(2);
        assertThat(estados.stream().filter(e -> e == 409)).hasSize(hilos - 2);
        assertThat(cuantos("SELECT coalesce(sum(stock), 0) FROM catalogo.articulo WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(8);
    }

    @Test
    void j23_las_unidades_reservadas_siguen_contando_para_el_limite_del_plan() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivoConPlan(BASE, unico("Reservadas"), null, 10);
        JsonNode p = crear(negocio, datos("nombre", "Con reservas", "articulos", List.of(articulo(skuAleatorio(), 5))));
        String aid = p.get("articulos").path(0).get("id").asText();
        EscenarioDeApi.ejecutar(BASE, "SELECT set_config('app.servicio', 'true', false); UPDATE catalogo.articulo SET stock_reservado = 3 WHERE id = '%s'".formatted(aid));
        String ruta = productoRuta(negocio, p.get("id").asText()) + "/articulos";
        // Regla elegida: suma de stock (5). Con 6 mas serian 11 > 10: 409. Si se restara lo reservado (2 + 6 = 8) pasaria.
        assertThat(codigo(llamar(post(ruta), dueno(negocio), articulo(skuAleatorio(), 6)), 409)).isEqualTo("LIMITE_DE_PLAN");
        // 5 + 5 = 10: justo en el limite, pasa.
        ok(llamar(post(ruta), dueno(negocio), articulo(skuAleatorio(), 5)), 201);
        // Subir stock se cuenta igual.
        assertThat(codigo(llamar(put(articuloRuta(negocio, aid) + "/stock"), dueno(negocio),
                datos("stock", 6, "motivo", "Conteo", "version", 0)), 409)).isEqualTo("LIMITE_DE_PLAN");
    }

    // ------------------------------------------------------------------ N4

    @Test
    void n4_dos_transacciones_que_agotan_los_ultimos_articulos_a_la_vez_dejan_el_producto_agotado() throws Exception {
        UUID negocio = negocio();
        JsonNode p = crear(negocio, ficha(categoria("ABIERTA"), List.of(articulo(skuAleatorio(), 1), articulo(skuAleatorio(), 1))));
        String id = p.get("id").asText();
        publicar(negocio, id);
        String a = p.get("articulos").path(0).get("id").asText();
        String b = p.get("articulos").path(1).get("id").asText();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (Connection uno = PostgresDePrueba.superusuario(BASE); Connection dos = PostgresDePrueba.superusuario(BASE)) {
            uno.setAutoCommit(false);
            dos.setAutoCommit(false);
            try (Statement s1 = uno.createStatement(); Statement s2 = dos.createStatement()) {
                s1.executeUpdate("UPDATE catalogo.articulo SET stock = 0 WHERE id = '%s'".formatted(a));
                Future<Integer> segunda = pool.submit(() -> s2.executeUpdate("UPDATE catalogo.articulo SET stock = 0 WHERE id = '%s'".formatted(b)));
                // La segunda espera el candado del producto (si no lo tomara, terminaria enseguida y dejaria el producto ACTIVO sin stock).
                assertThatThrownBy(() -> segunda.get(2, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
                uno.commit();
                segunda.get(30, TimeUnit.SECONDS);
                dos.commit();
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(unaFila("SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(id))).isEqualTo("AGOTADO");
    }
}
