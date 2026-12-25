package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.JWTClaimsSet;

import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * La búsqueda pública de productos (docs/93): los casos B1 a B14 y B16 a B18 por la API, con PostgreSQL real. Cada prueba arma sus
 * propias filas y las aísla con una categoría (o un texto) que solo ella usa: así ninguna depende del orden de las demás.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BusquedaPublicaApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);
    private static final String RUTA = "/v1/catalogo/productos";

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        registro.add("rutaluvianos.limite-de-tasa.busqueda-por-ip.maximo", () -> "1000000");
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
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

    private static String codificar(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** Pares clave, valor, clave, valor... ya sin codificar; se codifican aquí. */
    private MvcResult pedir(String... pares) throws Exception {
        return pedirConCabecera(null, pares);
    }

    private MvcResult pedirConCabecera(String autorizacion, String... pares) throws Exception {
        List<String> partes = new ArrayList<>();
        for (int i = 0; i < pares.length; i += 2) {
            partes.add("%s=%s".formatted(pares[i], codificar(pares[i + 1])));
        }
        var peticion = get(URI.create("%s?%s".formatted(RUTA, String.join("&", partes))));
        if (autorizacion != null) {
            peticion = peticion.header("Authorization", autorizacion);
        }
        return mvc.perform(peticion).andReturn();
    }

    private JsonNode ok(MvcResult r) throws Exception {
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(200);
        return json.readTree(r.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode buscar(String... pares) throws Exception {
        return ok(pedir(pares));
    }

    private void es400SinEco(String eco, String... pares) throws Exception {
        MvcResult r = pedir(pares);
        assertThat(r.getResponse().getStatus()).as("[%s]", String.join(",", pares)).isEqualTo(400);
        String cuerpo = r.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(json.readTree(cuerpo).get("codigo").asText()).isEqualTo("PETICION_INVALIDA");
        if (eco != null && eco.length() >= 5) {
            assertThat(cuerpo).as("el error no repite lo recibido").doesNotContain(eco);
        }
    }

    private static List<String> nombres(JsonNode respuesta) {
        List<String> nombres = new ArrayList<>();
        respuesta.get("productos").forEach(p -> nombres.add(p.get("nombre").asText()));
        return nombres;
    }

    private static List<String> ids(JsonNode respuesta) {
        List<String> ids = new ArrayList<>();
        respuesta.get("productos").forEach(p -> ids.add(p.get("id").asText()));
        return ids;
    }

    /** Un sufijo corto y único para que el texto de una prueba no choque con el de otra. */
    private static String marca() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private static UUID categoriaNueva() {
        return DATOS.categoria("Cat %s".formatted(marca()), null);
    }

    private static UUID productoActivo(UUID negocio, UUID categoria, String nombre, String precio, int stock) {
        UUID producto = DATOS.producto(negocio, nombre, null, "ACTIVO", categoria, Instant.now());
        DATOS.articulo(negocio, producto, "Pieza", precio, stock, 0);
        return producto;
    }

    // ------------------------------------------------------------------ B1

    @Test
    void b1_un_producto_activo_con_stock_de_un_negocio_activo_sale_con_nombre_precio_negocio_y_foto_principal() throws Exception {
        UUID categoria = categoriaNueva();
        UUID negocio = DATOS.negocioActivo("Tortilleria La Esperanza");
        UUID producto = productoActivo(negocio, categoria, "Tortillas de maiz", "25.50", 4);
        UUID fotoPrincipal = DATOS.foto(negocio, producto, 1, true);
        DATOS.foto(negocio, producto, 2, false);

        JsonNode respuesta = buscar("categoria", categoria.toString());

        assertThat(respuesta.get("total").asLong()).isEqualTo(1);
        assertThat(respuesta.get("productos")).hasSize(1);
        JsonNode tarjeta = respuesta.get("productos").path(0);
        assertThat(tarjeta.get("id").asText()).isEqualTo(producto.toString());
        assertThat(tarjeta.get("nombre").asText()).isEqualTo("Tortillas de maiz");
        assertThat(tarjeta.get("precio_desde").decimalValue()).isEqualByComparingTo(new BigDecimal("25.50"));
        assertThat(tarjeta.get("moneda").asText()).isEqualTo("MXN");
        assertThat(tarjeta.get("disponible").asBoolean()).isTrue();
        assertThat(tarjeta.get("negocio").get("id").asText()).isEqualTo(negocio.toString());
        assertThat(tarjeta.get("negocio").get("nombre").asText()).isEqualTo("Tortilleria La Esperanza");
        JsonNode foto = tarjeta.get("foto");
        assertThat(foto.get("ruta_200").asText()).isEqualTo("%s/%s_200.webp".formatted(negocio, fotoPrincipal));
        assertThat(foto.get("ruta_600").asText()).isEqualTo("%s/%s_600.webp".formatted(negocio, fotoPrincipal));
        Set<String> clavesDeFoto = new TreeSet<>();
        foto.fieldNames().forEachRemaining(clavesDeFoto::add);
        assertThat(clavesDeFoto).as("solo las rutas de 200 y 600: ni original ni 1200").containsExactly("ruta_200", "ruta_600");
    }

    @Test
    void b1_un_producto_sin_foto_sale_sin_foto() throws Exception {
        UUID categoria = categoriaNueva();
        UUID negocio = DATOS.negocioActivo("Sin fotos");
        productoActivo(negocio, categoria, "Sin foto", "1.00", 1);
        JsonNode tarjeta = buscar("categoria", categoria.toString()).get("productos").path(0);
        assertThat(tarjeta.get("foto").isNull()).isTrue();
    }

    // ------------------------------------------------------------------ B2

    @Test
    void b2_borrador_pausado_y_agotado_no_salen_ni_cuentan_en_el_total() throws Exception {
        UUID categoria = categoriaNueva();
        UUID negocio = DATOS.negocioActivo("Estados");
        UUID activo = productoActivo(negocio, categoria, "Activo", "5.00", 3);
        for (String estado : List.of("BORRADOR", "PAUSADO", "AGOTADO")) {
            UUID otro = DATOS.producto(negocio, "Producto %s".formatted(estado), null, estado, categoria, Instant.now());
            DATOS.articulo(negocio, otro, "Pieza", "5.00", 3, 0);
        }

        JsonNode respuesta = buscar("categoria", categoria.toString());

        assertThat(ids(respuesta)).containsExactly(activo.toString());
        assertThat(respuesta.get("total").asLong()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ B3

    @Test
    void b3_los_productos_de_un_negocio_en_revision_borrador_o_suspendido_no_salen_ni_cuentan() throws Exception {
        UUID categoria = categoriaNueva();
        UUID bueno = DATOS.negocioActivo("Aprobado");
        UUID visible = productoActivo(bueno, categoria, "Visible", "5.00", 3);
        for (String estado : List.of("EN_REVISION", "BORRADOR", "SUSPENDIDO")) {
            UUID negocio = DATOS.negocio("Negocio %s".formatted(estado), estado);
            productoActivo(negocio, categoria, "De %s".formatted(estado), "5.00", 3);
        }

        JsonNode respuesta = buscar("categoria", categoria.toString());

        assertThat(ids(respuesta)).containsExactly(visible.toString());
        assertThat(respuesta.get("total").asLong()).isEqualTo(1);
    }

    @Test
    void b3_un_negocio_que_se_suspende_desaparece_y_al_reactivarse_vuelve() throws Exception {
        UUID categoria = categoriaNueva();
        UUID negocio = DATOS.negocioActivo("Cambia");
        productoActivo(negocio, categoria, "Producto", "5.00", 3);
        assertThat(buscar("categoria", categoria.toString()).get("total").asLong()).isEqualTo(1);
        DATOS.ponerEstadoDeNegocio(negocio, "SUSPENDIDO");
        assertThat(buscar("categoria", categoria.toString()).get("total").asLong()).isZero();
        DATOS.ponerEstadoDeNegocio(negocio, "ACTIVO");
        assertThat(buscar("categoria", categoria.toString()).get("total").asLong()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ B4

    @Test
    void b4_precio_desde_y_disponible_solo_cuentan_articulos_con_stock() throws Exception {
        UUID categoria = categoriaNueva();
        UUID negocio = DATOS.negocioActivo("Articulos");
        UUID producto = DATOS.producto(negocio, "Con varios", null, "ACTIVO", categoria, Instant.now());
        DATOS.articulo(negocio, producto, "Sin stock barato", "2.00", 0, 0);
        DATOS.articulo(negocio, producto, "Todo reservado barato", "3.00", 2, 2);
        DATOS.articulo(negocio, producto, "Con stock", "9.00", 3, 0);
        DATOS.articulo(negocio, producto, "Con stock caro", "15.00", 1, 0);

        JsonNode tarjeta = buscar("categoria", categoria.toString()).get("productos").path(0);

        assertThat(tarjeta.get("precio_desde").decimalValue()).isEqualByComparingTo(new BigDecimal("9.00"));
        assertThat(tarjeta.get("disponible").asBoolean()).isTrue();
    }

    @Test
    void b4_un_producto_activo_cuyos_articulos_no_tienen_stock_no_sale() throws Exception {
        UUID categoria = categoriaNueva();
        UUID negocio = DATOS.negocioActivo("Sin existencias");
        UUID producto = DATOS.producto(negocio, "Fantasma", null, "ACTIVO", categoria, Instant.now());
        DATOS.articulo(negocio, producto, "Pieza", "4.00", 0, 0);
        DATOS.articulo(negocio, producto, "Apartada", "4.00", 1, 1);
        UUID sinArticulos = DATOS.producto(negocio, "Sin articulos", null, "ACTIVO", categoria, Instant.now());

        JsonNode respuesta = buscar("categoria", categoria.toString());

        assertThat(ids(respuesta)).doesNotContain(producto.toString(), sinArticulos.toString());
        assertThat(respuesta.get("total").asLong()).isZero();
    }

    // ------------------------------------------------------------------ B5

    @Test
    void b5_la_respuesta_entera_no_trae_costo_stock_sku_telefono_dueno_ni_ruta_original() throws Exception {
        UUID categoria = categoriaNueva();
        UUID negocio = DATOS.negocioActivo("Privacidad");
        UUID producto = productoActivo(negocio, categoria, "Con secretos", "30.00", 6);
        DATOS.foto(negocio, producto, 1, true);
        String sku = EscenarioDeApi.textos(BASE, "SELECT sku FROM catalogo.articulo WHERE producto_id = '%s'".formatted(producto)).getFirst();
        String dueno = EscenarioDeApi.textos(BASE, "SELECT usuario_dueno_id::text FROM catalogo.negocio WHERE id = '%s'".formatted(negocio)).getFirst();

        MvcResult r = pedir("categoria", categoria.toString());
        String cuerpo = r.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode respuesta = ok(r);

        assertThat(cuerpo).doesNotContain("costo").doesNotContain("stock").doesNotContain("stock_reservado").doesNotContain("sku")
                .doesNotContain("telefono").doesNotContain("usuario_dueno_id").doesNotContain("ruta_original")
                .doesNotContain("ruta_1200").doesNotContain("7.77").doesNotContain("2321234567")
                .doesNotContain(sku).doesNotContain(dueno);
        Set<String> claves = new TreeSet<>();
        respuesta.get("productos").path(0).fieldNames().forEachRemaining(claves::add);
        assertThat(claves).containsExactly("categoria_id", "disponible", "foto", "id", "moneda", "negocio", "nombre", "precio_desde");
        Set<String> clavesDeNegocio = new TreeSet<>();
        respuesta.get("productos").path(0).get("negocio").fieldNames().forEachRemaining(clavesDeNegocio::add);
        assertThat(clavesDeNegocio).containsExactly("id", "nombre");
        Set<String> clavesRaiz = new TreeSet<>();
        respuesta.fieldNames().forEachRemaining(clavesRaiz::add);
        assertThat(clavesRaiz).containsExactly("pagina", "productos", "tamano", "total");
    }

    // ------------------------------------------------------------------ B6

    @Test
    void b6_el_texto_no_distingue_mayusculas_ni_acentos_en_ningun_sentido() throws Exception {
        UUID negocio = DATOS.negocioActivo("Jabones");
        String m = marca();
        UUID acentuado = productoActivo(negocio, categoriaNueva(), "Jabón de barra %s".formatted(m), "10.00", 2);
        UUID mayusculas = productoActivo(negocio, categoriaNueva(), "PIÑATA ÁÉÍÓÚ %s".formatted(m), "10.00", 2);
        UUID sinAcento = productoActivo(negocio, categoriaNueva(), "Cafe de olla %s".formatted(m), "10.00", 2);

        for (String q : List.of("jabon %s".formatted(m), "JABON %s".formatted(m), "jabón %s".formatted(m), "JABÓN %s".formatted(m),
                "Jabón DE barra %s".formatted(m), "jab\u0301on %s".formatted(m), "barra jabon %s".formatted(m))) {
            assertThat(ids(buscar("q", q))).as("[%s]", q).containsExactly(acentuado.toString());
        }
        assertThat(ids(buscar("q", "pinata aeiou %s".formatted(m)))).containsExactly(mayusculas.toString());
        assertThat(ids(buscar("q", "piñata áéíóú %s".formatted(m)))).containsExactly(mayusculas.toString());
        assertThat(ids(buscar("q", "CAFÉ %s".formatted(m)))).containsExactly(sinAcento.toString());
        assertThat(ids(buscar("q", "cafe %s".formatted(m)))).containsExactly(sinAcento.toString());
        assertThat(ids(buscar("q", "jabonera %s".formatted(m)))).as("lo que no es subcadena no sale").isEmpty();
    }

    // ------------------------------------------------------------------ B7

    @Test
    void b7_q_tambien_busca_en_articulos_descripcion_y_valores_de_atributo() throws Exception {
        UUID negocio = DATOS.negocioActivo("Variado");
        UUID categoria = categoriaNueva();
        String m = marca();
        UUID porArticulo = DATOS.producto(negocio, "Uno %s".formatted(m), null, "ACTIVO", categoria, Instant.now());
        DATOS.articulo(negocio, porArticulo, "Presentacion zqarticulo%s".formatted(m), "5.00", 2, 0);
        UUID porDescripcion = DATOS.producto(negocio, "Dos %s".formatted(m), "Hecho con zqdescripcion%s".formatted(m), "ACTIVO", categoria,
                Instant.now());
        DATOS.articulo(negocio, porDescripcion, "Pieza", "5.00", 2, 0);
        UUID porAtributoDelProducto = productoActivo(negocio, categoria, "Tres %s".formatted(m), "5.00", 2);
        UUID atributoDeProducto = DATOS.atributo(categoria, "Material", "PRODUCTO", false);
        DATOS.valor(negocio, porAtributoDelProducto, null, atributoDeProducto, "Algodon zqvalor%s".formatted(m));
        UUID porAtributoDelArticulo = DATOS.producto(negocio, "Cuatro %s".formatted(m), null, "ACTIVO", categoria, Instant.now());
        UUID articulo = DATOS.articulo(negocio, porAtributoDelArticulo, "Pieza", "5.00", 2, 0);
        UUID atributoDeArticulo = DATOS.atributo(categoria, "Talla", "ARTICULO", false);
        DATOS.valor(negocio, null, articulo, atributoDeArticulo, "XL zqtalla%s".formatted(m));
        UUID articuloSinStock = DATOS.producto(negocio, "Cinco %s".formatted(m), null, "ACTIVO", categoria, Instant.now());
        DATOS.articulo(negocio, articuloSinStock, "Pieza", "5.00", 2, 0);
        DATOS.articulo(negocio, articuloSinStock, "Agotado zqagotado%s".formatted(m), "5.00", 0, 0);

        assertThat(ids(buscar("q", "zqarticulo%s".formatted(m)))).containsExactly(porArticulo.toString());
        assertThat(ids(buscar("q", "ZQDESCRIPCION%s".formatted(m)))).containsExactly(porDescripcion.toString());
        assertThat(ids(buscar("q", "zqvalor%s".formatted(m)))).containsExactly(porAtributoDelProducto.toString());
        assertThat(ids(buscar("q", "zqtalla%s".formatted(m)))).containsExactly(porAtributoDelArticulo.toString());
        assertThat(ids(buscar("q", "zqagotado%s".formatted(m)))).as("un artículo sin stock no hace salir al producto").isEmpty();
        assertThat(ids(buscar("q", "Algodon %s".formatted(m)))).as("varias palabras: cada una en algún lado")
                .containsExactly(porAtributoDelProducto.toString());
    }

    // ------------------------------------------------------------------ B8

    @Test
    void una_palabra_no_puede_empezar_en_un_articulo_y_terminar_en_otro() throws Exception {
        UUID negocio = DATOS.negocioActivo("Separador");
        UUID categoria = categoriaNueva();
        String m = marca();
        UUID producto = DATOS.producto(negocio, "Cosa %s".formatted(m), "Texto", "ACTIVO", categoria, Instant.now());
        DATOS.articulo(negocio, producto, "zqab%s".formatted(m), "5.00", 1, 0);
        DATOS.articulo(negocio, producto, "cdzq%s".formatted(m), "5.00", 1, 0);
        UUID atributo = DATOS.atributo(categoria, "Marca", "PRODUCTO", false);
        UUID otroAtributo = DATOS.atributo(categoria, "Modelo", "PRODUCTO", false);
        DATOS.valor(negocio, producto, null, atributo, "uno%s".formatted(m));
        DATOS.valor(negocio, producto, null, otroAtributo, "dos%s".formatted(m));

        assertThat(ids(buscar("q", "zqab%s".formatted(m)))).containsExactly(producto.toString());
        assertThat(ids(buscar("q", "%scdzq".formatted(m)))).as("fin de un artículo + inicio del siguiente").isEmpty();
        assertThat(ids(buscar("q", "%sdos".formatted(m)))).as("fin de un valor + inicio del siguiente").isEmpty();
    }

    @Test
    void b8_porcentaje_guion_bajo_y_diagonal_son_texto_literal_y_no_comodin() throws Exception {
        UUID negocio = DATOS.negocioActivo("Comodines");
        UUID categoria = categoriaNueva();
        String m = marca();
        UUID porcentaje = productoActivo(negocio, categoria, "Algodon 100%% %s".formatted(m), "5.00", 2);
        UUID milAlgodon = productoActivo(negocio, categoria, "Algodon 1000 %s".formatted(m), "5.00", 2);
        UUID guionBajo = productoActivo(negocio, categoria, "caja a_b %s".formatted(m), "5.00", 2);
        UUID sinGuionBajo = productoActivo(negocio, categoria, "caja ab %s".formatted(m), "5.00", 2);
        UUID diagonal = productoActivo(negocio, categoria, "ruta a\\b %s".formatted(m), "5.00", 2);

        assertThat(ids(buscar("q", "100%% %s".formatted(m)))).containsExactly(porcentaje.toString());
        assertThat(ids(buscar("q", "%", "categoria", categoria.toString()))).as("% solo es un %").containsExactly(porcentaje.toString());
        assertThat(ids(buscar("q", "a_b %s".formatted(m)))).containsExactly(guionBajo.toString());
        assertThat(ids(buscar("q", "_", "categoria", categoria.toString()))).containsExactly(guionBajo.toString());
        assertThat(ids(buscar("q", "a\\b %s".formatted(m)))).containsExactly(diagonal.toString());
        assertThat(ids(buscar("q", "\\", "categoria", categoria.toString()))).containsExactly(diagonal.toString());
        assertThat(ids(buscar("q", "1000 %s".formatted(m)))).containsExactly(milAlgodon.toString());
        assertThat(sinGuionBajo).isNotNull();
    }

    @Test
    void b8_comillas_inyeccion_emoji_y_nul_nunca_dan_500_ni_error_de_sql() throws Exception {
        UUID negocio = DATOS.negocioActivo("Abuso");
        productoActivo(negocio, categoriaNueva(), "Producto normal", "5.00", 2);
        long productosAntes = EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto");

        for (String q : List.of("'", "\"", "''; DROP TABLE catalogo.producto; --", "' OR '1'='1", "a' || (SELECT 1) || '", "😀", "👨‍👩‍👧",
                "\u202e", "\u0000", "a\u0000b", "a\nb", "\t", "%00", "\\x00", "${jndi:ldap://x}", "{{7*7}}", "ÿ\ufffd", "\ud800",
                "a".repeat(81), "a".repeat(5000))) {
            MvcResult r = pedir("q", q);
            int estado = r.getResponse().getStatus();
            String cuerpo = r.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(estado).as("[%s]", q.length() > 20 ? q.substring(0, 20) : q).isIn(200, 400);
            assertThat(cuerpo).doesNotContainIgnoringCase("postgres").doesNotContainIgnoringCase("syntax")
                    .doesNotContainIgnoringCase("ERROR:").doesNotContain("catalogo.").doesNotContainIgnoringCase("select ")
                    .doesNotContain("Exception");
            if (estado == 200) {
                assertThat(json.readTree(cuerpo).get("total").asLong()).as("[%s] no encuentra nada", q).isZero();
            } else if (q.length() > 3) {
                assertThat(cuerpo).as("el error no repite lo recibido").doesNotContain(q);
            }
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto")).as("la tabla sigue entera").isEqualTo(productosAntes);
    }

    @Test
    void b8_el_largo_maximo_de_q_son_80_caracteres() throws Exception {
        assertThat(pedir("q", "a".repeat(80)).getResponse().getStatus()).isEqualTo(200);
        es400SinEco("a".repeat(81), "q", "a".repeat(81));
        es400SinEco("a".repeat(5000), "q", "a".repeat(5000));
        // Se cuentan caracteres, no unidades de UTF-16: 80 emojis caben, 81 no.
        assertThat(pedir("q", "😀".repeat(80)).getResponse().getStatus()).isEqualTo(200);
        es400SinEco(null, "q", "😀".repeat(81));
        es400SinEco(null, "q", "");
        es400SinEco(null, "q", "   ");
    }

    // ------------------------------------------------------------------ B9

    @Test
    void b9_categoria_incluye_sus_subcategorias_y_un_id_desconocido_no_se_distingue_de_una_vacia() throws Exception {
        UUID negocio = DATOS.negocioActivo("Categorias");
        UUID padre = DATOS.categoria("Padre %s".formatted(marca()), null);
        UUID hija = DATOS.categoria("Hija %s".formatted(marca()), padre);
        UUID otra = DATOS.categoria("Otra %s".formatted(marca()), null);
        UUID vacia = DATOS.categoria("Vacia %s".formatted(marca()), null);
        UUID deHija = productoActivo(negocio, hija, "En la hija", "5.00", 2);
        UUID dePadre = productoActivo(negocio, padre, "En el padre", "5.00", 2);
        UUID deOtra = productoActivo(negocio, otra, "En otra", "5.00", 2);

        assertThat(ids(buscar("categoria", padre.toString()))).containsExactlyInAnyOrder(deHija.toString(), dePadre.toString());
        assertThat(ids(buscar("categoria", hija.toString()))).containsExactly(deHija.toString());
        assertThat(ids(buscar("categoria", otra.toString()))).containsExactly(deOtra.toString());
        assertThat(buscar("categoria", padre.toString()).get("total").asLong()).isEqualTo(2);

        String deVacia = pedir("categoria", vacia.toString()).getResponse().getContentAsString();
        String deInexistente = pedir("categoria", UUID.randomUUID().toString()).getResponse().getContentAsString();
        assertThat(pedir("categoria", UUID.randomUUID().toString()).getResponse().getStatus()).isEqualTo(200);
        assertThat(deInexistente).as("el mismo cuerpo exista o no la categoría").isEqualTo(deVacia);
        es400SinEco("no-es-uuid", "categoria", "no-es-uuid");
        es400SinEco(null, "categoria", "1-1-1-1-1");
        es400SinEco(null, "categoria", "' OR 1=1 --");
        es400SinEco(null, "categoria", "");
    }

    // ------------------------------------------------------------------ B10

    @Test
    void b10_atr_filtra_por_un_atributo_marcado_visible_en_filtro_en_producto_y_en_articulo() throws Exception {
        UUID negocio = DATOS.negocioActivo("Atributos");
        UUID categoria = categoriaNueva();
        UUID color = DATOS.atributo(categoria, "Color", "PRODUCTO", true);
        UUID talla = DATOS.atributo(categoria, "Talla", "ARTICULO", true);
        UUID rojo = productoActivo(negocio, categoria, "Camisa roja", "50.00", 2);
        DATOS.valor(negocio, rojo, null, color, "Rojo");
        UUID azul = productoActivo(negocio, categoria, "Camisa azul", "50.00", 2);
        DATOS.valor(negocio, azul, null, color, "Azul");
        UUID conTalla = DATOS.producto(negocio, "Camisa M", null, "ACTIVO", categoria, Instant.now());
        UUID articuloM = DATOS.articulo(negocio, conTalla, "M", "50.00", 2, 0);
        DATOS.valor(negocio, null, articuloM, talla, "M");
        UUID tallaAgotada = DATOS.producto(negocio, "Camisa G", null, "ACTIVO", categoria, Instant.now());
        DATOS.articulo(negocio, tallaAgotada, "Pieza", "50.00", 2, 0);
        UUID articuloG = DATOS.articulo(negocio, tallaAgotada, "G", "50.00", 0, 0);
        DATOS.valor(negocio, null, articuloG, talla, "G");

        assertThat(ids(buscar("categoria", categoria.toString(), "atr", "%s:Rojo".formatted(color)))).containsExactly(rojo.toString());
        assertThat(ids(buscar("categoria", categoria.toString(), "atr", "%s:azul".formatted(color)))).containsExactly(azul.toString());
        assertThat(ids(buscar("categoria", categoria.toString(), "atr", "%s:ROJO".formatted(color)))).containsExactly(rojo.toString());
        assertThat(ids(buscar("categoria", categoria.toString(), "atr", "%s:Verde".formatted(color)))).isEmpty();
        assertThat(ids(buscar("categoria", categoria.toString(), "atr", "%s:M".formatted(talla)))).containsExactly(conTalla.toString());
        assertThat(ids(buscar("categoria", categoria.toString(), "atr", "%s:G".formatted(talla))))
                .as("la talla de un artículo sin stock no cuenta").isEmpty();
        assertThat(ids(buscar("categoria", categoria.toString(), "atr", "%s:Rojo".formatted(color), "atr", "%s:M".formatted(talla))))
                .as("varios filtros se suman (Y)").isEmpty();
        assertThat(buscar("categoria", categoria.toString(), "atr", "%s:Rojo".formatted(color)).get("total").asLong()).isEqualTo(1);
    }

    @Test
    void h2_el_filtro_por_atributo_compara_el_id_del_atributo_y_no_solo_el_valor() throws Exception {
        UUID negocio = DATOS.negocioActivo("Dos atributos");
        UUID categoria = categoriaNueva();
        UUID color = DATOS.atributo(categoria, "Color", "PRODUCTO", true);
        UUID acabado = DATOS.atributo(categoria, "Acabado", "PRODUCTO", true);
        UUID rojoEnColor = productoActivo(negocio, categoria, "Rojo en color", "5.00", 2);
        DATOS.valor(negocio, rojoEnColor, null, color, "Rojo");
        UUID rojoEnAcabado = productoActivo(negocio, categoria, "Rojo en acabado", "5.00", 2);
        DATOS.valor(negocio, rojoEnAcabado, null, acabado, "Rojo");
        UUID tallaRoja = DATOS.producto(negocio, "Talla roja", null, "ACTIVO", categoria, Instant.now());
        UUID art = DATOS.articulo(negocio, tallaRoja, "Pieza", "5.00", 2, 0);
        DATOS.valor(negocio, null, art, acabado, "Rojo");

        assertThat(ids(buscar("categoria", categoria.toString(), "atr", "%s:Rojo".formatted(color)))).containsExactly(rojoEnColor.toString());
        assertThat(ids(buscar("categoria", categoria.toString(), "atr", "%s:Rojo".formatted(acabado))))
                .containsExactlyInAnyOrder(rojoEnAcabado.toString(), tallaRoja.toString());
    }

    @Test
    void h3_q_por_valor_de_atributo_de_un_articulo_exige_que_el_articulo_tenga_unidades_disponibles() throws Exception {
        UUID negocio = DATOS.negocioActivo("Valor de articulo");
        UUID categoria = categoriaNueva();
        UUID talla = DATOS.atributo(categoria, "Talla", "ARTICULO", false);
        String m = marca();
        UUID producto = DATOS.producto(negocio, "Camisa %s".formatted(m), null, "ACTIVO", categoria, Instant.now());
        UUID conStock = DATOS.articulo(negocio, producto, "Con stock", "5.00", 2, 0);
        UUID sinStock = DATOS.articulo(negocio, producto, "Sin stock", "5.00", 0, 0);
        UUID reservado = DATOS.articulo(negocio, producto, "Reservado", "5.00", 3, 3);
        DATOS.valor(negocio, null, conStock, talla, "zqbuena%s".formatted(m));
        DATOS.valor(negocio, null, sinStock, talla, "zqagotada%s".formatted(m));
        DATOS.valor(negocio, null, reservado, talla, "zqreservada%s".formatted(m));

        assertThat(ids(buscar("q", "zqbuena%s".formatted(m)))).containsExactly(producto.toString());
        assertThat(ids(buscar("q", "zqagotada%s".formatted(m)))).as("artículo sin stock").isEmpty();
        assertThat(ids(buscar("q", "zqreservada%s".formatted(m)))).as("artículo todo reservado").isEmpty();
    }

    @Test
    void d12_un_valor_de_atr_de_exactamente_200_caracteres_pasa_y_con_201_da_400() throws Exception {
        UUID categoria = categoriaNueva();
        UUID atributo = DATOS.atributo(categoria, "Largo", "PRODUCTO", true);
        assertThat(pedir("atr", "%s:%s".formatted(atributo, "x".repeat(200))).getResponse().getStatus()).isEqualTo(200);
        es400SinEco(null, "atr", "%s:%s".formatted(atributo, "x".repeat(201)));
    }

    @Test
    void x13_con_la_configuracion_por_defecto_8_palabras_pasan_y_9_dan_400() throws Exception {
        assertThat(pedir("q", "a b c d e f g h").getResponse().getStatus()).isEqualTo(200);
        es400SinEco(null, "q", "a b c d e f g h i");
    }

    @Test
    void b10_un_atributo_que_no_es_visible_en_filtro_o_no_existe_da_el_mismo_400_y_los_filtros_malos_tambien() throws Exception {
        UUID categoria = categoriaNueva();
        UUID oculto = DATOS.atributo(categoria, "Interno", "PRODUCTO", false);
        UUID visible = DATOS.atributo(categoria, "Color", "PRODUCTO", true);
        MvcResult delOculto = pedir("atr", "%s:x".formatted(oculto));
        MvcResult delInexistente = pedir("atr", "%s:x".formatted(UUID.randomUUID()));
        assertThat(delOculto.getResponse().getStatus()).isEqualTo(400);
        assertThat(delInexistente.getResponse().getStatus()).isEqualTo(400);
        JsonNode a = json.readTree(delOculto.getResponse().getContentAsString());
        JsonNode b = json.readTree(delInexistente.getResponse().getContentAsString());
        assertThat(a.get("detail")).isEqualTo(b.get("detail"));
        assertThat(a.get("codigo")).isEqualTo(b.get("codigo"));
        assertThat(delOculto.getResponse().getContentAsString()).doesNotContain(oculto.toString());
        assertThat(pedir("atr", "%s:x".formatted(visible)).getResponse().getStatus()).isEqualTo(200);
        es400SinEco(null, "atr", "sin-dos-puntos");
        es400SinEco(null, "atr", "no-uuid:valor");
        es400SinEco(null, "atr", "%s:".formatted(visible));
        es400SinEco(null, "atr", "%s:%s".formatted(visible, "\u0000"));
        es400SinEco(null, "atr", "%s:%s".formatted(visible, "x".repeat(201)));
        es400SinEco(null, "atr", "%s:uno".formatted(visible), "atr", "%s:dos".formatted(visible));
    }

    @Test
    void b10_mas_de_cinco_filtros_atr_da_400_y_cinco_pasan() throws Exception {
        UUID categoria = categoriaNueva();
        List<String> pares = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            pares.add("atr");
            pares.add("%s:v".formatted(DATOS.atributo(categoria, "A%d".formatted(i), "PRODUCTO", true)));
        }
        assertThat(pedir(pares.toArray(String[]::new)).getResponse().getStatus()).isEqualTo(200);
        pares.add("atr");
        pares.add("%s:v".formatted(DATOS.atributo(categoria, "A6", "PRODUCTO", true)));
        es400SinEco(null, pares.toArray(String[]::new));
    }

    // ------------------------------------------------------------------ B11

    @Test
    void b11_el_rango_de_precio_incluye_los_extremos_y_solo_cuentan_articulos_con_stock() throws Exception {
        UUID negocio = DATOS.negocioActivo("Precios");
        UUID categoria = categoriaNueva();
        UUID diez = productoActivo(negocio, categoria, "Diez", "10.00", 2);
        UUID veinte = productoActivo(negocio, categoria, "Veinte", "20.00", 2);
        UUID quince = productoActivo(negocio, categoria, "Quince", "15.00", 2);
        UUID veinteSinStock = DATOS.producto(negocio, "Veinte agotado", null, "ACTIVO", categoria, Instant.now());
        DATOS.articulo(negocio, veinteSinStock, "Agotado", "20.00", 0, 0);
        DATOS.articulo(negocio, veinteSinStock, "Caro", "50.00", 2, 0);
        UUID mixto = DATOS.producto(negocio, "Mixto", null, "ACTIVO", categoria, Instant.now());
        DATOS.articulo(negocio, mixto, "Barato", "1.00", 2, 0);
        DATOS.articulo(negocio, mixto, "Caro", "100.00", 2, 0);

        String c = categoria.toString();
        assertThat(ids(buscar("categoria", c, "precio_min", "10", "precio_max", "20"))).containsExactlyInAnyOrder(
                diez.toString(), veinte.toString(), quince.toString());
        assertThat(ids(buscar("categoria", c, "precio_min", "10.00", "precio_max", "10.00"))).containsExactly(diez.toString());
        assertThat(ids(buscar("categoria", c, "precio_min", "20"))).containsExactlyInAnyOrder(veinte.toString(),
                veinteSinStock.toString(), mixto.toString());
        assertThat(ids(buscar("categoria", c, "precio_max", "9.99"))).containsExactly(mixto.toString());
        assertThat(ids(buscar("categoria", c, "precio_min", "30", "precio_max", "40"))).as("ningún artículo cae ahí").isEmpty();
        assertThat(ids(buscar("categoria", c, "precio_min", "10.01", "precio_max", "14.99"))).isEmpty();
        assertThat(ids(buscar("categoria", c, "precio_min", "999999999.99"))).isEmpty();
        assertThat(buscar("categoria", c, "precio_min", "10", "precio_max", "20").get("total").asLong()).isEqualTo(3);
    }

    @Test
    void b11_un_rango_mal_formado_da_400_sin_eco() throws Exception {
        es400SinEco(null, "precio_min", "20", "precio_max", "10");
        for (String malo : List.of("-1", "-0.01", "NaN", "Infinity", "1.234", "1234567890", "1e3", "1E3", "abc", "", " ", "1,5", "1.", ".5",
                "0x10", "+5", "5 ", "١٢", "99999999999999999999999999")) {
            es400SinEco(malo.isBlank() ? null : malo, "precio_min", malo);
            es400SinEco(malo.isBlank() ? null : malo, "precio_max", malo);
        }
        assertThat(pedir("precio_min", "999999999").getResponse().getStatus()).isEqualTo(200);
        assertThat(pedir("precio_max", "0").getResponse().getStatus()).isEqualTo(200);
        assertThat(pedir("precio_min", "0.5", "precio_max", "0.50").getResponse().getStatus()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ B12

    @Test
    void b12_zona_solo_deja_negocios_con_sucursal_activa_en_esa_zona() throws Exception {
        UUID categoria = categoriaNueva();
        UUID zonaUno = UUID.randomUUID();
        UUID zonaDos = UUID.randomUUID();
        UUID enUno = DATOS.negocioActivo("En zona uno");
        DATOS.sucursal(enUno, zonaUno, true);
        UUID enDos = DATOS.negocioActivo("En zona dos");
        DATOS.sucursal(enDos, zonaDos, true);
        UUID inactiva = DATOS.negocioActivo("Sucursal inactiva");
        DATOS.sucursal(inactiva, zonaUno, false);
        UUID sinSucursal = DATOS.negocioActivo("Sin sucursal");
        UUID pEnUno = productoActivo(enUno, categoria, "P uno", "5.00", 2);
        UUID pEnDos = productoActivo(enDos, categoria, "P dos", "5.00", 2);
        productoActivo(inactiva, categoria, "P inactiva", "5.00", 2);
        productoActivo(sinSucursal, categoria, "P sin sucursal", "5.00", 2);

        assertThat(ids(buscar("categoria", categoria.toString(), "zona", zonaUno.toString()))).containsExactly(pEnUno.toString());
        assertThat(ids(buscar("categoria", categoria.toString(), "zona", zonaDos.toString()))).containsExactly(pEnDos.toString());
        assertThat(ids(buscar("categoria", categoria.toString(), "zona", UUID.randomUUID().toString()))).isEmpty();
        assertThat(buscar("categoria", categoria.toString()).get("total").asLong()).as("sin zona salen los cuatro").isEqualTo(4);
        es400SinEco("zona-mala", "zona", "zona-mala");
    }

    @Test
    void b12_un_negocio_suspendido_no_sale_por_zona() throws Exception {
        UUID categoria = categoriaNueva();
        UUID zona = UUID.randomUUID();
        UUID suspendido = DATOS.negocio("Suspendido en zona", "SUSPENDIDO");
        DATOS.sucursal(suspendido, zona, true);
        productoActivo(suspendido, categoria, "No sale", "5.00", 2);
        assertThat(buscar("categoria", categoria.toString(), "zona", zona.toString()).get("total").asLong()).isZero();
    }

    // ------------------------------------------------------------------ B13

    @Test
    void b13_cada_orden_ordena_como_dice() throws Exception {
        UUID negocio = DATOS.negocioActivo("Ordenes");
        UUID categoria = categoriaNueva();
        Instant base = Instant.parse("2026-01-01T00:00:00Z");
        UUID caro = DATOS.producto(negocio, "Caro", null, "ACTIVO", categoria, base);
        DATOS.articulo(negocio, caro, "Pieza", "30.00", 1, 0);
        UUID barato = DATOS.producto(negocio, "Barato", null, "ACTIVO", categoria, base.plusSeconds(10));
        DATOS.articulo(negocio, barato, "Pieza", "10.00", 1, 0);
        UUID medio = DATOS.producto(negocio, "Medio", null, "ACTIVO", categoria, base.plusSeconds(20));
        DATOS.articulo(negocio, medio, "Pieza", "20.00", 1, 0);
        String c = categoria.toString();

        assertThat(ids(buscar("categoria", c, "orden", "precio_asc"))).containsExactly(barato.toString(), medio.toString(), caro.toString());
        assertThat(ids(buscar("categoria", c, "orden", "precio_desc"))).containsExactly(caro.toString(), medio.toString(), barato.toString());
        assertThat(ids(buscar("categoria", c, "orden", "reciente"))).containsExactly(medio.toString(), barato.toString(), caro.toString());
        assertThat(ids(buscar("categoria", c))).as("sin orden y sin texto: lo más reciente primero")
                .containsExactly(medio.toString(), barato.toString(), caro.toString());
    }

    @Test
    void b13_relevancia_pone_primero_el_nombre_luego_el_articulo_y_luego_la_descripcion() throws Exception {
        UUID negocio = DATOS.negocioActivo("Relevancia");
        UUID categoria = categoriaNueva();
        String palabra = "zr%s".formatted(marca());
        Instant base = Instant.parse("2026-01-01T00:00:00Z");
        // El más reciente va por descripción y el más viejo por nombre: la relevancia gana a la fecha.
        UUID porNombre = DATOS.producto(negocio, "Cosa %s".formatted(palabra), null, "ACTIVO", categoria, base);
        DATOS.articulo(negocio, porNombre, "Pieza", "5.00", 1, 0);
        UUID porArticulo = DATOS.producto(negocio, "Otra", null, "ACTIVO", categoria, base.plusSeconds(10));
        DATOS.articulo(negocio, porArticulo, "Presentacion %s".formatted(palabra), "5.00", 1, 0);
        UUID porDescripcion = DATOS.producto(negocio, "Tercera", "Con %s".formatted(palabra), "ACTIVO", categoria, base.plusSeconds(20));
        DATOS.articulo(negocio, porDescripcion, "Pieza", "5.00", 1, 0);

        assertThat(ids(buscar("q", palabra, "orden", "relevancia"))).containsExactly(porNombre.toString(), porArticulo.toString(),
                porDescripcion.toString());
        assertThat(ids(buscar("q", palabra))).as("con texto y sin orden, relevancia").containsExactly(porNombre.toString(),
                porArticulo.toString(), porDescripcion.toString());
        assertThat(ids(buscar("q", palabra, "orden", "reciente"))).containsExactly(porDescripcion.toString(), porArticulo.toString(),
                porNombre.toString());
    }

    @Test
    void b13_con_varias_palabras_la_relevancia_suma_la_de_cada_una() throws Exception {
        UUID negocio = DATOS.negocioActivo("Suma");
        UUID categoria = categoriaNueva();
        String uno = "zu%s".formatted(marca());
        String dos = "zd%s".formatted(marca());
        Instant base = Instant.parse("2026-01-01T00:00:00Z");
        // A: las dos palabras en el nombre (3 + 3). B: la primera en el nombre y la segunda en la descripcion (3 + 1).
        // C: las dos en la descripcion (1 + 1), el MAS reciente: si solo contara una palabra, C empataria con B y ganaria por fecha.
        UUID a = DATOS.producto(negocio, "%s %s".formatted(uno, dos), null, "ACTIVO", categoria, base);
        DATOS.articulo(negocio, a, "Pieza", "5.00", 1, 0);
        UUID b = DATOS.producto(negocio, "Cosa %s".formatted(uno), "Lleva %s".formatted(dos), "ACTIVO", categoria, base.plusSeconds(10));
        DATOS.articulo(negocio, b, "Pieza", "5.00", 1, 0);
        UUID c = DATOS.producto(negocio, "Otra", "Con %s y %s".formatted(uno, dos), "ACTIVO", categoria, base.plusSeconds(20));
        DATOS.articulo(negocio, c, "Pieza", "5.00", 1, 0);

        assertThat(ids(buscar("q", "%s %s".formatted(uno, dos)))).containsExactly(a.toString(), b.toString(), c.toString());
        assertThat(ids(buscar("q", "%s %s".formatted(dos, uno)))).as("el orden de las palabras no cambia nada")
                .containsExactly(a.toString(), b.toString(), c.toString());
    }

    @Test
    void b13_relevancia_sin_texto_y_cualquier_otro_orden_dan_400() throws Exception {
        es400SinEco(null, "orden", "relevancia");
        es400SinEco("PRECIO_ASC", "orden", "PRECIO_ASC");
        es400SinEco("popularidad", "orden", "popularidad");
        es400SinEco(null, "orden", "");
        es400SinEco("precio_asc, id", "orden", "precio_asc, id");
        es400SinEco("1; DROP", "orden", "1; DROP TABLE catalogo.producto");
    }

    @Test
    void b13_el_desempate_por_id_hace_que_las_paginas_no_repitan_ni_salten() throws Exception {
        UUID negocio = DATOS.negocioActivo("Empates");
        UUID categoria = categoriaNueva();
        Instant mismaFecha = Instant.parse("2026-02-02T00:00:00Z");
        List<String> creados = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            UUID p = DATOS.producto(negocio, "Igual %d".formatted(i), null, "ACTIVO", categoria, mismaFecha);
            DATOS.articulo(negocio, p, "Pieza", "12.00", 1, 0);
            creados.add(p.toString());
        }
        for (String orden : List.of("precio_asc", "precio_desc", "reciente")) {
            List<String> recorridas = new ArrayList<>();
            for (int pagina = 0; pagina < 4; pagina++) {
                recorridas.addAll(ids(buscar("categoria", categoria.toString(), "orden", orden, "tamano", "2", "pagina", "%d".formatted(pagina))));
            }
            assertThat(recorridas).as(orden).hasSize(7).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(creados);
            List<String> porId = new ArrayList<>(creados);
            java.util.Collections.sort(porId);
            if ("reciente".equals(orden)) {
                java.util.Collections.reverse(porId);
            }
            assertThat(recorridas).as("%s: el empate se rompe por id", orden).isEqualTo(porId);
        }
    }

    // ------------------------------------------------------------------ B14

    @Test
    void b14_la_paginacion_es_base_0_y_el_total_es_la_suma_real() throws Exception {
        UUID negocio = DATOS.negocioActivo("Paginas");
        UUID categoria = categoriaNueva();
        Set<String> todos = new HashSet<>();
        for (int i = 0; i < 7; i++) {
            todos.add(productoActivo(negocio, categoria, "P%d".formatted(i), "5.00", 1).toString());
        }
        String c = categoria.toString();
        JsonNode cero = buscar("categoria", c, "tamano", "3", "pagina", "0");
        JsonNode uno = buscar("categoria", c, "tamano", "3", "pagina", "1");
        JsonNode dos = buscar("categoria", c, "tamano", "3", "pagina", "2");
        JsonNode tres = buscar("categoria", c, "tamano", "3", "pagina", "3");
        assertThat(ids(cero)).hasSize(3);
        assertThat(ids(uno)).hasSize(3);
        assertThat(ids(dos)).hasSize(1);
        assertThat(ids(tres)).as("más allá del final: vacía, no error").isEmpty();
        for (JsonNode pagina : List.of(cero, uno, dos, tres)) {
            assertThat(pagina.get("total").asLong()).isEqualTo(7);
            assertThat(pagina.get("tamano").asInt()).isEqualTo(3);
        }
        assertThat(cero.get("pagina").asInt()).isZero();
        assertThat(dos.get("pagina").asInt()).isEqualTo(2);
        Set<String> unidos = new HashSet<>(ids(cero));
        unidos.addAll(ids(uno));
        unidos.addAll(ids(dos));
        assertThat(unidos).isEqualTo(todos);
        JsonNode porDefecto = buscar("categoria", c);
        assertThat(porDefecto.get("tamano").asInt()).as("tamaño por defecto").isEqualTo(20);
        assertThat(porDefecto.get("pagina").asInt()).isZero();
        assertThat(buscar("categoria", c, "tamano", "50").get("tamano").asInt()).isEqualTo(50);
        assertThat(buscar("categoria", c, "tamano", "1").get("productos")).hasSize(1);
    }

    @Test
    void b14_tamano_pagina_y_filas_alcanzables_fuera_de_rango_dan_400() throws Exception {
        for (String malo : List.of("0", "51", "-1", "abc", "", "1.5", "100000000000", "1e1")) {
            es400SinEco(malo.isEmpty() ? null : malo, "tamano", malo);
        }
        for (String malo : List.of("-1", "abc", "", "1.5", "99999999999")) {
            es400SinEco(malo.isEmpty() ? null : malo, "pagina", malo);
        }
        assertThat(pedir("pagina", "200", "tamano", "50").getResponse().getStatus()).as("10,000 justo").isEqualTo(200);
        es400SinEco(null, "pagina", "201", "tamano", "50");
        assertThat(pedir("pagina", "10000", "tamano", "1").getResponse().getStatus()).isEqualTo(200);
        es400SinEco(null, "pagina", "10001", "tamano", "1");
        es400SinEco(null, "pagina", "999999999", "tamano", "50");
    }

    // ------------------------------------------------------------------ B15

    @Test
    void b15_si_un_producto_cambia_entre_dos_paginas_la_segunda_es_coherente_y_sin_500() throws Exception {
        UUID negocio = DATOS.negocioActivo("Cambios");
        UUID categoria = categoriaNueva();
        Instant base = Instant.parse("2026-03-01T00:00:00Z");
        List<UUID> productos = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            UUID p = DATOS.producto(negocio, "C%d".formatted(i), null, "ACTIVO", categoria, base.plusSeconds(i));
            DATOS.articulo(negocio, p, "Pieza", "5.00", 1, 0);
            productos.add(p);
        }
        String c = categoria.toString();
        JsonNode primera = buscar("categoria", c, "tamano", "2", "pagina", "0", "orden", "reciente");
        assertThat(primera.get("total").asLong()).isEqualTo(6);

        DATOS.ponerEstadoDeProducto(productos.get(2), "PAUSADO");
        DATOS.ponerStock(EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.articulo WHERE producto_id = '%s'".formatted(productos.get(1)))
                .stream().map(UUID::fromString).findFirst().orElseThrow(), 0);
        DATOS.ponerEstadoDeNegocio(negocio, "SUSPENDIDO");
        JsonNode segunda = buscar("categoria", c, "tamano", "2", "pagina", "1", "orden", "reciente");

        assertThat(segunda.get("total").asLong()).as("el total de la segunda lectura es el de ese momento").isZero();
        assertThat(ids(segunda)).isEmpty();
        DATOS.ponerEstadoDeNegocio(negocio, "ACTIVO");
        JsonNode tercera = buscar("categoria", c, "tamano", "2", "pagina", "1", "orden", "reciente");
        assertThat(tercera.get("total").asLong()).isEqualTo(4);
        assertThat(ids(tercera)).hasSize(2).doesNotContain(productos.get(2).toString(), productos.get(1).toString());
    }

    @Test
    void b15_con_cambios_en_marcha_cada_respuesta_viene_de_una_sola_lectura_y_nunca_es_500() throws Exception {
        UUID negocio = DATOS.negocioActivo("Marea");
        UUID categoria = categoriaNueva();
        List<UUID> productos = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            productos.add(productoActivo(negocio, categoria, "M%d".formatted(i), "5.00", 1));
        }
        AtomicBoolean seguir = new AtomicBoolean(true);
        AtomicReference<Throwable> falloDelCambiador = new AtomicReference<>();
        Thread cambiador = new Thread(() -> {
            try {
                int vuelta = 0;
                while (seguir.get()) {
                    UUID p = productos.get(vuelta % productos.size());
                    DATOS.ponerEstadoDeProducto(p, vuelta % 2 == 0 ? "PAUSADO" : "ACTIVO");
                    if (vuelta % 5 == 0) {
                        DATOS.ponerEstadoDeNegocio(negocio, vuelta % 10 == 0 ? "SUSPENDIDO" : "ACTIVO");
                    }
                    vuelta++;
                }
            } catch (RuntimeException e) {
                falloDelCambiador.set(e);
            }
        });
        cambiador.start();
        try {
            for (int i = 0; i < 60; i++) {
                MvcResult r = pedir("categoria", categoria.toString(), "tamano", "50");
                assertThat(r.getResponse().getStatus()).isEqualTo(200);
                JsonNode respuesta = json.readTree(r.getResponse().getContentAsString());
                assertThat(respuesta.get("total").asLong()).as("total y tarjetas son de la misma lectura")
                        .isEqualTo(respuesta.get("productos").size());
                assertThat(ids(respuesta)).doesNotHaveDuplicates();
            }
        } finally {
            seguir.set(false);
            cambiador.join();
            DATOS.ponerEstadoDeNegocio(negocio, "ACTIVO");
        }
        assertThat(falloDelCambiador.get()).isNull();
    }

    // ------------------------------------------------------------------ B16

    @Test
    void b16_dos_negocios_con_productos_de_igual_nombre_salen_los_dos_y_se_distinguen_por_negocio() throws Exception {
        UUID categoria = categoriaNueva();
        UUID uno = DATOS.negocioActivo("Tienda Hermanos");
        UUID dos = DATOS.negocioActivo("Tienda Hermanos");
        UUID otro = DATOS.negocioActivo("Otra Tienda");
        productoActivo(uno, categoria, "Pan de sal", "5.00", 2);
        productoActivo(dos, categoria, "Pan de sal", "6.00", 2);
        productoActivo(otro, categoria, "Pan de sal", "7.00", 2);

        JsonNode respuesta = buscar("categoria", categoria.toString(), "q", "pan de sal");

        assertThat(respuesta.get("total").asLong()).isEqualTo(3);
        Set<String> negocios = new HashSet<>();
        respuesta.get("productos").forEach(p -> negocios.add(p.get("negocio").get("id").asText()));
        assertThat(negocios).containsExactlyInAnyOrder(uno.toString(), dos.toString(), otro.toString());
    }

    // ------------------------------------------------------------------ B17

    @Test
    void b17_sin_sesion_con_token_invalido_y_con_cualquier_rol_da_el_mismo_200() throws Exception {
        UUID categoria = categoriaNueva();
        UUID negocio = DATOS.negocioActivo("Para todos");
        productoActivo(negocio, categoria, "Publico", "5.00", 2);
        DATOS.producto(negocio, "Borrador del dueno", null, "BORRADOR", categoria, Instant.now());
        DATOS.producto(negocio, "Pausado del dueno", null, "PAUSADO", categoria, Instant.now());
        UUID otraCategoriaDeOtro = categoria;

        String sinSesion = pedir("categoria", otraCategoriaDeOtro.toString()).getResponse().getContentAsString();
        JsonNode referencia = json.readTree(sinSesion);
        assertThat(referencia.get("total").asLong()).isEqualTo(1);
        Instant ayer = Instant.now().minusSeconds(86400);
        List<String> autorizaciones = List.of(
                "Bearer basura",
                "Bearer ",
                "Basic dXNlcjpwdw==",
                "Bearer %s".formatted(TokensDePrueba.acceso(PAR, "dueno:%s".formatted(negocio))),
                "Bearer %s".formatted(TokensDePrueba.acceso(PAR, "empleado:%s".formatted(UUID.randomUUID()))),
                "Bearer %s".formatted(TokensDePrueba.firmar(PAR, c -> c.claim("amr", List.of("pwd", "mfa", "app")), UUID.randomUUID(), "admin")),
                "Bearer %s".formatted(TokensDePrueba.firmar(PAR, c -> c.expirationTime(java.util.Date.from(ayer)), UUID.randomUUID(), "dueno:%s".formatted(negocio))),
                "Bearer %s".formatted(TokensDePrueba.hs256("secreto-secreto-secreto-secreto-12".getBytes(StandardCharsets.UTF_8), "k",
                        new JWTClaimsSet.Builder().subject("x").build())));
        for (String autorizacion : autorizaciones) {
            MvcResult r = pedirConCabecera(autorizacion, "categoria", otraCategoriaDeOtro.toString());
            assertThat(r.getResponse().getStatus()).as(autorizacion.substring(0, Math.min(18, autorizacion.length()))).isEqualTo(200);
            assertThat(r.getResponse().getContentAsString()).as("el resultado no cambia con la sesión").isEqualTo(sinSesion);
        }
        assertThat(sinSesion).doesNotContain("Borrador del dueno").doesNotContain("Pausado del dueno");
    }

    // ------------------------------------------------------------------ B18

    @Test
    void b18_los_parametros_desconocidos_se_ignoran() throws Exception {
        UUID categoria = categoriaNueva();
        UUID negocio = DATOS.negocioActivo("Ignora");
        productoActivo(negocio, categoria, "Uno", "5.00", 2);
        String limpio = pedir("categoria", categoria.toString()).getResponse().getContentAsString();

        assertThat(pedir("categoria", categoria.toString(), "foo", "bar", "ordenar", "x", "Q", "otra", "debug", "true", "x[]", "1")
                .getResponse().getContentAsString()).isEqualTo(limpio);
        assertThat(pedir("categoria", categoria.toString(), "foo", "a", "foo", "b").getResponse().getContentAsString())
                .as("un desconocido repetido tampoco molesta").isEqualTo(limpio);
    }

    @Test
    void b18_un_parametro_conocido_repetido_da_400_sin_eco_y_atr_si_puede_repetirse() throws Exception {
        es400SinEco("valoruno", "q", "valoruno", "q", "valordos");
        es400SinEco("valordos", "q", "valoruno", "q", "valordos");
        es400SinEco(null, "categoria", UUID.randomUUID().toString(), "categoria", UUID.randomUUID().toString());
        es400SinEco(null, "precio_min", "1", "precio_min", "2");
        es400SinEco(null, "precio_max", "1", "precio_max", "2");
        es400SinEco(null, "zona", UUID.randomUUID().toString(), "zona", UUID.randomUUID().toString());
        es400SinEco(null, "orden", "reciente", "orden", "reciente");
        es400SinEco(null, "pagina", "0", "pagina", "0");
        es400SinEco(null, "tamano", "5", "tamano", "5");
        UUID categoria = categoriaNueva();
        UUID a = DATOS.atributo(categoria, "A", "PRODUCTO", true);
        UUID b = DATOS.atributo(categoria, "B", "PRODUCTO", true);
        assertThat(pedir("atr", "%s:x".formatted(a), "atr", "%s:y".formatted(b)).getResponse().getStatus()).isEqualTo(200);
    }
}
