package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.JWTClaimsSet;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.ImagenesDePrueba;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/**
 * Fotos del producto (docs/90): casos F1, F3 a F7, F9 a F15, F17 a F19 y F24 por la API, con PostgreSQL real, la carpeta de
 * imágenes en un directorio temporal y WebP de verdad.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ImagenesApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final Par PAR = TokensDePrueba.nuevoPar();
    private static final Path CARPETA = carpetaTemporal();

    private static Path carpetaTemporal() {
        try {
            return Files.createTempDirectory("fotos-api-");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.jwt.jwks-cache-ttl", () -> "PT1H");
        registro.add("rutaluvianos.imagenes.carpeta", CARPETA::toString);
    }

    private static final java.util.List<Path> DESECHOS = new java.util.concurrent.CopyOnWriteArrayList<>();

    @AfterAll
    static void apagar() {
        DESECHOS.forEach(ImagenesDePrueba::borrarRecursivo);
        ImagenesDePrueba.borrarRecursivo(CARPETA);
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

    private static String encargado(UUID negocio) {
        return bearer(c -> { }, UUID.randomUUID(), "encargado:%s".formatted(negocio));
    }

    private static String empleado(UUID negocio) {
        return bearer(c -> { }, UUID.randomUUID(), "empleado:%s".formatted(negocio));
    }

    private static String adminAjeno() {
        return bearer(c -> c.claim("amr", List.of("pwd", "mfa", "app")), UUID.randomUUID(), "admin");
    }

    private static UUID negocio(Integer maxFotos) {
        UUID id = EscenarioDeApi.crearNegocioActivo(BASE, "Fotos %s".formatted(UUID.randomUUID().toString().substring(0, 8)));
        fijarFotos(id, maxFotos);
        return id;
    }

    private static void fijarFotos(UUID negocio, Integer maxFotos) {
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.limite_de_plan_negocio SET max_fotos = %s WHERE negocio_id = '%s'"
                .formatted(maxFotos == null ? "NULL" : maxFotos, negocio));
    }

    /** Cambia el estado del negocio como superusuario, saltándose los disparadores (el camino normal tiene sus pruebas). */
    private static void ponerEstado(UUID negocio, String estado) {
        EscenarioDeApi.ejecutar(BASE, "SET session_replication_role = replica", """
                UPDATE catalogo.negocio SET estado = '%s', motivo_suspension = %s WHERE id = '%s'
                """.formatted(estado, "SUSPENDIDO".equals(estado) ? "'Revision de pruebas'" : "NULL", negocio));
    }

    private static String ruta(UUID negocio, String producto) {
        return "/v1/negocios/%s/productos/%s/imagenes".formatted(negocio, producto);
    }

    private static MockMultipartFile archivo(String nombre, String tipo, byte[] bytes) {
        return new MockMultipartFile("archivo", nombre, tipo, bytes);
    }

    private MvcResult subir(UUID negocio, String producto, String autorizacion, byte[] bytes) throws Exception {
        return mvc.perform(multipart(ruta(negocio, producto)).file(archivo("foto.jpg", "image/jpeg", bytes))
                .header("Authorization", autorizacion)).andReturn();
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

    private MvcResult llamar(MockHttpServletRequestBuilder peticion, String autorizacion, Object cuerpo) throws Exception {
        if (autorizacion != null) {
            peticion.header("Authorization", autorizacion);
        }
        if (cuerpo != null) {
            peticion.contentType(MediaType.APPLICATION_JSON).content(cuerpo instanceof String t ? t : json.writeValueAsString(cuerpo));
        }
        return mvc.perform(peticion).andReturn();
    }

    private String borrador(UUID negocio) throws Exception {
        return ok(llamar(post("/v1/negocios/%s/productos".formatted(negocio)), dueno(negocio), Map.of("nombre", "Galletas")), 201)
                .get("id").asText();
    }

    private static String categoriaAbierta() {
        return EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Abarrotes'").getFirst();
    }

    private String publicado(UUID negocio, int stock) throws Exception {
        Map<String, Object> articulo = new LinkedHashMap<>();
        articulo.put("sku", "SKU-%s".formatted(UUID.randomUUID().toString().substring(0, 8)));
        articulo.put("nombre", "Bolsa");
        articulo.put("precio", 25.5);
        articulo.put("costo", 12.5);
        articulo.put("stock", stock);
        articulo.put("unidadVenta", "pieza");
        Map<String, Object> ficha = new LinkedHashMap<>();
        ficha.put("nombre", "Galletas");
        ficha.put("descripcion", "Rico");
        ficha.put("categoriaId", categoriaAbierta());
        ficha.put("pesoKg", 0.5);
        ficha.put("altoCm", 10);
        ficha.put("anchoCm", 8);
        ficha.put("largoCm", 12);
        ficha.put("articulos", List.of(articulo));
        String id = ok(llamar(post("/v1/negocios/%s/productos".formatted(negocio)), dueno(negocio), ficha), 201).get("id").asText();
        ok(llamar(post("/v1/negocios/%s/productos/%s/publicar".formatted(negocio, id)), dueno(negocio), null), 200);
        return id;
    }

    private JsonNode subirBien(UUID negocio, String producto, byte[] bytes) throws Exception {
        return ok(subir(negocio, producto, dueno(negocio), bytes), 201);
    }

    private JsonNode listar(UUID negocio, String producto) throws Exception {
        return ok(llamar(get(ruta(negocio, producto)), dueno(negocio), null), 200);
    }

    private static long cuantos(String sql) {
        return EscenarioDeApi.contar(BASE, sql);
    }

    private static long filas(String producto) {
        return cuantos("SELECT count(*) FROM catalogo.imagen_producto WHERE producto_id = '%s'".formatted(producto));
    }

    private static long archivosDelNegocio(UUID negocio) {
        return ImagenesDePrueba.archivosEn(CARPETA.resolve(negocio.toString()));
    }

    private byte[] servido(String ruta) throws Exception {
        MvcResult r = mvc.perform(get("/v1/catalogo/imagenes/%s".formatted(ruta))).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        return r.getResponse().getContentAsByteArray();
    }

    private static BufferedImage leer(byte[] webp) throws Exception {
        return ImageIO.read(new ByteArrayInputStream(webp));
    }

    // ------------------------------------------------------------------ F1

    @Test
    void f1_sube_jpg_png_y_webp_y_guarda_tres_tamanos_webp_sin_agrandar() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        byte[][] entradas = {ImagenesDePrueba.jpg(2000, 1000), ImagenesDePrueba.png(1500, 3000), ImagenesDePrueba.webp(900, 700)};
        List<JsonNode> subidas = new ArrayList<>();
        for (byte[] e : entradas) {
            subidas.add(subirBien(negocio, producto, e));
        }
        JsonNode primera = subidas.getFirst();
        assertThat(primera.get("principal").asBoolean()).isTrue();
        assertThat(subidas.get(1).get("principal").asBoolean()).isFalse();
        assertThat(subidas.get(2).get("orden").asInt()).isEqualTo(3);
        assertThat(primera.has("ruta_original")).isFalse();
        assertThat(primera.toString()).doesNotContain("foto.jpg");
        for (JsonNode s : subidas) {
            for (String campo : List.of("ruta_200", "ruta_600", "ruta_1200")) {
                String ruta = s.get(campo).asText();
                assertThat(ruta).startsWith("%s/".formatted(negocio)).endsWith(".webp").doesNotStartWith("/").doesNotContain("..");
            }
        }
        // 2000x1000: lados mayores 200, 600 y 1200 exactos.
        assertThat(lados(subidas.getFirst(), "ruta_200")).containsExactly(200, 100);
        assertThat(lados(subidas.getFirst(), "ruta_600")).containsExactly(600, 300);
        assertThat(lados(subidas.getFirst(), "ruta_1200")).containsExactly(1200, 600);
        assertThat(lados(subidas.get(1), "ruta_1200")).containsExactly(600, 1200);
        // 900x700: nunca se agranda; el de 1200 queda en su tamaño y el de 600 se reduce.
        assertThat(lados(subidas.get(2), "ruta_1200")).containsExactly(900, 700);
        assertThat(lados(subidas.get(2), "ruta_600")).containsExactly(600, 467);
        assertThat(lados(subidas.get(2), "ruta_200")).containsExactly(200, 156);
        assertThat(archivosDelNegocio(negocio)).isEqualTo(9);
        assertThat(filas(producto)).isEqualTo(3);
        // Los archivos son WebP de verdad (RIFF....WEBP).
        byte[] archivo = servido(primera.get("ruta_600").asText());
        assertThat(new String(archivo, 0, 4, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("RIFF");
        assertThat(new String(archivo, 8, 4, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("WEBP");
    }

    private int[] lados(JsonNode foto, String campo) throws Exception {
        BufferedImage imagen = leer(servido(foto.get(campo).asText()));
        return new int[] {imagen.getWidth(), imagen.getHeight()};
    }

    @Test
    void f1_una_foto_vertical_del_celular_con_exif_se_endereza_antes_de_quitarle_el_exif() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        // 400x200 con orientación 6 (girar 90 grados): tiene que quedar más alta que ancha.
        JsonNode foto = subirBien(negocio, producto, ImagenesDePrueba.jpgConExif(400, 200, 6));
        assertThat(lados(foto, "ruta_1200")).containsExactly(200, 400);
    }

    // ------------------------------------------------------------------ F3

    @Test
    void f3_los_tres_archivos_no_traen_exif_ni_gps_ni_modelo_leyendo_los_bytes() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        byte[] conExif = ImagenesDePrueba.jpgConExif(1600, 1200, 1);
        assertThat(ImagenesDePrueba.contiene(conExif, "Exif")).as("la entrada de prueba SÍ trae EXIF").isTrue();
        assertThat(ImagenesDePrueba.contiene(conExif, ImagenesDePrueba.MODELO_DE_CELULAR)).isTrue();
        JsonNode foto = subirBien(negocio, producto, conExif);
        for (String campo : List.of("ruta_200", "ruta_600", "ruta_1200")) {
            byte[] archivo = Files.readAllBytes(CARPETA.resolve(foto.get(campo).asText()));
            assertThat(ImagenesDePrueba.contiene(archivo, "Exif")).as(campo).isFalse();
            assertThat(ImagenesDePrueba.contiene(archivo, "EXIF")).as(campo).isFalse();
            assertThat(ImagenesDePrueba.contiene(archivo, ImagenesDePrueba.MODELO_DE_CELULAR)).as(campo).isFalse();
            assertThat(ImagenesDePrueba.contiene(archivo, ImagenesDePrueba.COORDENADA)).as(campo).isFalse();
            assertThat(ImagenesDePrueba.contiene(archivo, "XMP")).as(campo).isFalse();
            assertThat(ImagenesDePrueba.contiene(archivo, "ICCP")).as(campo).isFalse();
            assertThat(ImagenesDePrueba.contiene(archivo, "GPS")).as(campo).isFalse();
        }
    }

    // ------------------------------------------------------------------ F4 · F5 · F6

    @Test
    void f4_el_plan_de_una_foto_da_409_con_el_limite_y_la_rechazada_no_deja_archivos() throws Exception {
        UUID negocio = negocio(1);
        String producto = borrador(negocio);
        subirBien(negocio, producto, ImagenesDePrueba.jpg(300, 300));
        long antes = archivosDelNegocio(negocio);
        MvcResult r = subir(negocio, producto, dueno(negocio), ImagenesDePrueba.jpg(300, 300));
        JsonNode problema = ok(r, 409);
        assertThat(problema.get("codigo").asText()).isEqualTo("LIMITE_DE_PLAN");
        assertThat(problema.get("detail").asText()).contains("1");
        assertThat(archivosDelNegocio(negocio)).isEqualTo(antes).isEqualTo(3);
        assertThat(filas(producto)).isEqualTo(1);
        assertThat(cuantos("SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s' AND accion = 'SUBIR_IMAGEN' AND resultado = 'ok'"
                .formatted(negocio))).isEqualTo(1);
    }

    @Test
    void f4_el_tope_absoluto_de_cinco_por_producto_tambien_da_409() throws Exception {
        UUID negocio = negocio(99);
        String producto = borrador(negocio);
        for (int i = 0; i < 5; i++) {
            subirBien(negocio, producto, ImagenesDePrueba.jpg(100 + i, 100));
        }
        MvcResult r = subir(negocio, producto, dueno(negocio), ImagenesDePrueba.jpg(100, 100));
        assertThat(codigo(r, 409)).isEqualTo("LIMITE_DE_PLAN");
        assertThat(filas(producto)).isEqualTo(5);
        assertThat(archivosDelNegocio(negocio)).isEqualTo(15);
    }

    @Test
    void f5_un_plan_sin_limite_de_fotos_deja_subir_hasta_cinco_y_no_mas() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        for (int i = 0; i < 5; i++) {
            subirBien(negocio, producto, ImagenesDePrueba.png(120 + i, 90));
        }
        assertThat(codigo(subir(negocio, producto, dueno(negocio), ImagenesDePrueba.png(120, 90)), 409)).isEqualTo("LIMITE_DE_PLAN");
        assertThat(filas(producto)).isEqualTo(5);
    }

    @Test
    void f6_un_negocio_sin_fila_de_limites_da_409_plan_no_configurado() throws Exception {
        UUID negocio = negocio(5);
        String producto = borrador(negocio);
        EscenarioDeApi.ejecutar(BASE, "DELETE FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(negocio));
        assertThat(codigo(subir(negocio, producto, dueno(negocio), ImagenesDePrueba.jpg(100, 100)), 409)).isEqualTo("PLAN_NO_CONFIGURADO");
        assertThat(filas(producto)).isZero();
        assertThat(archivosDelNegocio(negocio)).isZero();
    }

    // ------------------------------------------------------------------ F7 · F9 · F10 · F11

    @Test
    void f7_un_archivo_que_dice_ser_jpeg_pero_sus_bytes_no_lo_son_da_415() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        Map<String, byte[]> falsos = new LinkedHashMap<>();
        falsos.put("ejecutable", ImagenesDePrueba.ejecutable());
        falsos.put("html", ImagenesDePrueba.html());
        falsos.put("svg", ImagenesDePrueba.svg());
        falsos.put("pdf", ImagenesDePrueba.pdf());
        for (var falso : falsos.entrySet()) {
            MvcResult r = mvc.perform(multipart(ruta(negocio, producto)).file(archivo("foto.jpg", "image/jpeg", falso.getValue()))
                    .header("Authorization", dueno(negocio))).andReturn();
            assertThat(r.getResponse().getStatus()).as(falso.getKey()).isEqualTo(415);
            assertThat(r.getResponse().getContentAsString()).doesNotContain("alert(1)");
        }
        // Y al revés: una foto buena con Content-Type y extensión mentirosos se acepta, porque manda la firma.
        MvcResult r = mvc.perform(multipart(ruta(negocio, producto)).file(archivo("virus.exe", "application/x-msdownload", ImagenesDePrueba.png(80, 80)))
                .header("Authorization", dueno(negocio))).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        assertThat(filas(producto)).isEqualTo(1);
    }

    @Test
    void f9_truncado_corrupto_vacio_o_sin_parte_archivo_da_400_sin_eco_ni_500() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        byte[] buena = ImagenesDePrueba.jpg(800, 600);
        byte[] truncada = java.util.Arrays.copyOf(buena, buena.length / 3);
        byte[] corrupta = buena.clone();
        for (int i = 200; i < corrupta.length - 4; i += 7) {
            corrupta[i] = (byte) 0x5A;
        }
        byte[] pngTruncado = java.util.Arrays.copyOf(ImagenesDePrueba.png(500, 500), 60);
        for (byte[] mala : new byte[][] {truncada, pngTruncado, new byte[0]}) {
            MvcResult r = subir(negocio, producto, dueno(negocio), mala);
            assertThat(r.getResponse().getStatus()).isEqualTo(400);
            assertThat(r.getResponse().getContentAsString()).doesNotContain("Exception").doesNotContain("at mx.");
        }
        int estado = subir(negocio, producto, dueno(negocio), corrupta).getResponse().getStatus();
        assertThat(estado).as("un JPG con datos alterados: se rechaza o se recompone, nunca 500").isIn(201, 400);
        MvcResult sinParte = mvc.perform(multipart(ruta(negocio, producto)).file(new MockMultipartFile("otra", "x.jpg", "image/jpeg", buena))
                .header("Authorization", dueno(negocio))).andReturn();
        assertThat(sinParte.getResponse().getStatus()).isEqualTo(400);
        MvcResult noEsMultipart = mvc.perform(post(ruta(negocio, producto)).contentType(MediaType.APPLICATION_JSON).content("{}")
                .header("Authorization", dueno(negocio))).andReturn();
        assertThat(noEsMultipart.getResponse().getStatus()).isIn(400, 415);
        assertThat(filas(producto)).isLessThanOrEqualTo(1);
        assertThat(archivosDelNegocio(negocio)).isEqualTo(filas(producto) * 3);
    }

    @Test
    void f10_una_foto_heic_da_415_y_dice_que_el_front_debe_convertirla() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        for (String marca : List.of("heic", "heix", "mif1", "hevc")) {
            byte[] heic = ImagenesDePrueba.heic();
            System.arraycopy(marca.getBytes(java.nio.charset.StandardCharsets.US_ASCII), 0, heic, 8, 4);
            MvcResult r = mvc.perform(multipart(ruta(negocio, producto)).file(archivo("IMG_0001.HEIC", "image/heic", heic))
                    .header("Authorization", dueno(negocio))).andReturn();
            JsonNode problema = ok(r, 415);
            assertThat(problema.get("detail").asText()).contains("HEIC").contains("JPG, PNG o WebP").contains("antes de subirla");
        }
        assertThat(filas(producto)).isZero();
        assertThat(archivosDelNegocio(negocio)).isZero();
    }

    @Test
    void f11_el_nombre_original_se_ignora_y_las_rutas_las_pone_el_servidor() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        String mil = "a".repeat(1000);
        List<String> nombres = List.of("../../../etc/passwd", "/etc/cron.d/x.jpg", "foto\u0000.jpg", "\uD83D\uDE00.jpg", "%s.jpg".formatted(mil),
                "..\\..\\windows.jpg");
        for (String nombre : nombres) {
            MvcResult r = mvc.perform(multipart(ruta(negocio, producto)).file(archivo(nombre, "image/jpeg", ImagenesDePrueba.jpg(90, 90)))
                    .header("Authorization", dueno(negocio))).andReturn();
            String texto = r.getResponse().getContentAsString();
            if (r.getResponse().getStatus() == 201) {
                assertThat(texto).doesNotContain("passwd").doesNotContain("cron").doesNotContain(mil).doesNotContain("windows");
            } else {
                assertThat(r.getResponse().getStatus()).as(nombre).isEqualTo(409);
            }
        }
        // Todo lo que se escribió está dentro de la carpeta del negocio y con nombre de UUID.
        try (var archivos = Files.list(CARPETA.resolve(negocio.toString()))) {
            archivos.forEach(a -> assertThat(a.getFileName().toString()).matches("[0-9a-f-]{36}_(200|600|1200)\\.webp"));
        }
        assertThat(Files.exists(CARPETA.resolve("etc"))).isFalse();
        assertThat(cuantos("SELECT count(*) FROM catalogo.auditoria WHERE datos_despues::text LIKE '%passwd%' OR datos_despues::text LIKE '%foto%'"))
                .isZero();
    }

    // ------------------------------------------------------------------ F12 · F13

    @Test
    void f12_sin_permiso_es_el_mismo_403_exista_o_no_el_negocio_y_el_producto_ajeno_es_el_mismo_404() throws Exception {
        UUID negocio = negocio(null);
        UUID otro = negocio(null);
        String producto = borrador(negocio);
        JsonNode foto = subirBien(negocio, producto, ImagenesDePrueba.jpg(100, 100));
        String fotoId = foto.get("id").asText();
        String sinRol = bearer(c -> { }, UUID.randomUUID());
        List<String> intrusos = List.of(empleado(negocio), sinRol, dueno(otro), encargado(otro), adminAjeno());
        String cuerpoOrden = "{\"orden\":[\"%s\"],\"version\":0}".formatted(fotoId);
        for (String intruso : intrusos) {
            String subir403 = null;
            for (UUID n : List.of(negocio, UUID.randomUUID())) {
                for (String p : List.of(producto, UUID.randomUUID().toString())) {
                    MvcResult subir = subir(n, p, intruso, ImagenesDePrueba.jpg(50, 50));
                    MvcResult borrar = llamar(delete("%s/%s".formatted(ruta(n, p), fotoId)), intruso, null);
                    MvcResult reordenar = llamar(put("%s/orden".formatted(ruta(n, p))), intruso, cuerpoOrden);
                    MvcResult principal = llamar(put("%s/%s/principal".formatted(ruta(n, p), fotoId)), intruso, null);
                    for (MvcResult r : List.of(subir, borrar, reordenar, principal)) {
                        assertThat(r.getResponse().getStatus()).isEqualTo(403);
                        String texto = r.getResponse().getContentAsString();
                        JsonNode problema = json.readTree(texto);
                        String normalizado = "%s|%s|%s".formatted(problema.get("codigo"), problema.get("title"), problema.get("detail"));
                        if (subir403 == null) {
                            subir403 = normalizado;
                        }
                        assertThat(normalizado).isEqualTo(subir403);
                    }
                }
            }
        }
        // Un producto de OTRO negocio dentro de mi URL: el mismo 404 que uno que no existe.
        String productoAjeno = borrador(otro);
        MvcResult ajeno = subir(negocio, productoAjeno, dueno(negocio), ImagenesDePrueba.jpg(50, 50));
        MvcResult inexistente = subir(negocio, UUID.randomUUID().toString(), dueno(negocio), ImagenesDePrueba.jpg(50, 50));
        assertThat(ajeno.getResponse().getStatus()).isEqualTo(404);
        assertThat(cuerpo(ajeno).get("codigo")).isEqualTo(cuerpo(inexistente).get("codigo"));
        assertThat(cuerpo(ajeno).get("detail")).isEqualTo(cuerpo(inexistente).get("detail"));
        assertThat(inexistente.getResponse().getStatus()).isEqualTo(404);
        assertThat(filas(producto)).isEqualTo(1);
        assertThat(filas(productoAjeno)).isZero();
    }

    @Test
    void f12_un_encargado_si_puede_y_un_empleado_no() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        assertThat(subir(negocio, producto, encargado(negocio), ImagenesDePrueba.jpg(60, 60)).getResponse().getStatus()).isEqualTo(201);
        assertThat(subir(negocio, producto, empleado(negocio), ImagenesDePrueba.jpg(60, 60)).getResponse().getStatus()).isEqualTo(403);
    }

    @Test
    void f13_un_negocio_no_activo_no_sube_fotos_pero_suspendido_si_borra_y_reordena() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        JsonNode a = subirBien(negocio, producto, ImagenesDePrueba.jpg(100, 100));
        JsonNode b = subirBien(negocio, producto, ImagenesDePrueba.jpg(110, 100));
        JsonNode ahora = listar(negocio, producto);
        for (String estado : List.of("BORRADOR", "EN_REVISION", "SUSPENDIDO")) {
            ponerEstado(negocio, estado);
            assertThat(codigo(subir(negocio, producto, dueno(negocio), ImagenesDePrueba.jpg(50, 50)), 409)).as(estado).isEqualTo("NEGOCIO_NO_ACTIVO");
        }
        // Sigue SUSPENDIDO: reordenar y borrar sí.
        Map<String, Object> orden = Map.of("orden", List.of(b.get("id").asText(), a.get("id").asText()), "version", ahora.get("version").asLong());
        JsonNode reordenado = ok(llamar(put("%s/orden".formatted(ruta(negocio, producto))), dueno(negocio), orden), 200);
        assertThat(reordenado.get("imagenes").path(0).get("id").asText()).isEqualTo(b.get("id").asText());
        ok(llamar(delete("%s/%s".formatted(ruta(negocio, producto), a.get("id").asText())), dueno(negocio), null), 200);
        assertThat(filas(producto)).isEqualTo(1);
    }

    // ------------------------------------------------------------------ F14 · F15 · F17

    @Test
    void f14_borrar_la_principal_pasa_la_principal_a_la_siguiente_borra_los_archivos_y_audita() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        JsonNode a = subirBien(negocio, producto, ImagenesDePrueba.jpg(100, 100));
        JsonNode b = subirBien(negocio, producto, ImagenesDePrueba.jpg(120, 100));
        JsonNode c = subirBien(negocio, producto, ImagenesDePrueba.jpg(130, 100));
        assertThat(archivosDelNegocio(negocio)).isEqualTo(9);
        JsonNode despues = ok(llamar(delete("%s/%s".formatted(ruta(negocio, producto), a.get("id").asText())), dueno(negocio), null), 200);
        JsonNode fotos = despues.get("imagenes");
        assertThat(fotos).hasSize(2);
        assertThat(fotos.path(0).get("id").asText()).isEqualTo(b.get("id").asText());
        assertThat(fotos.path(0).get("principal").asBoolean()).isTrue();
        assertThat(fotos.path(0).get("orden").asInt()).isEqualTo(1);
        assertThat(fotos.get(1).get("id").asText()).isEqualTo(c.get("id").asText());
        assertThat(fotos.get(1).get("orden").asInt()).isEqualTo(2);
        assertThat(fotos.get(1).get("principal").asBoolean()).isFalse();
        assertThat(archivosDelNegocio(negocio)).isEqualTo(6);
        for (String campo : List.of("ruta_200", "ruta_600", "ruta_1200")) {
            assertThat(Files.exists(CARPETA.resolve(a.get(campo).asText()))).isFalse();
        }
        assertThat(cuantos("SELECT count(*) FROM catalogo.imagen_producto WHERE producto_id = '%s' AND principal".formatted(producto))).isEqualTo(1);
        assertThat(cuantos("SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s' AND accion = 'BORRAR_IMAGEN' AND resultado = 'ok'"
                .formatted(negocio))).isEqualTo(1);
        // Borrar una foto que ya no existe (o de otro producto) es 404.
        assertThat(llamar(delete("%s/%s".formatted(ruta(negocio, producto), a.get("id").asText())), dueno(negocio), null)
                .getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void f15_marcar_principal_y_reordenar_dejan_una_sola_principal_y_orden_sin_huecos() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ids.add(subirBien(negocio, producto, ImagenesDePrueba.jpg(100 + i, 100)).get("id").asText());
        }
        JsonNode antes = listar(negocio, producto);
        // Marcar la tercera como principal: el orden no cambia y la principal es una sola.
        JsonNode marcada = ok(llamar(put("%s/%s/principal".formatted(ruta(negocio, producto), ids.get(2))), dueno(negocio),
                Map.of("version", antes.get("version").asLong())), 200);
        assertThat(principales(marcada)).containsExactly(ids.get(2));
        assertThat(ordenes(marcada)).containsExactly(ids.getFirst(), ids.get(1), ids.get(2));
        assertThat(marcada.get("version").asLong()).isGreaterThan(antes.get("version").asLong());
        // Reordenar con la versión nueva: invierte; la principal sigue siendo la misma foto.
        Map<String, Object> inversa = Map.of("orden", List.of(ids.get(2), ids.get(1), ids.getFirst()), "version", marcada.get("version").asLong());
        JsonNode reordenada = ok(llamar(put("%s/orden".formatted(ruta(negocio, producto))), dueno(negocio), inversa), 200);
        assertThat(ordenes(reordenada)).containsExactly(ids.get(2), ids.get(1), ids.getFirst());
        assertThat(principales(reordenada)).containsExactly(ids.get(2));
        for (int i = 0; i < 3; i++) {
            assertThat(reordenada.get("imagenes").get(i).get("orden").asInt()).isEqualTo(i + 1);
        }
        // La principal se pasa de una foto a otra que está ANTES en el orden y viceversa (el índice parcial no admite dos a la vez).
        JsonNode haciaAtras = ok(llamar(put("%s/%s/principal".formatted(ruta(negocio, producto), ids.getFirst())), dueno(negocio), null), 200);
        assertThat(principales(haciaAtras)).containsExactly(ids.getFirst());
        JsonNode haciaAdelante = ok(llamar(put("%s/%s/principal".formatted(ruta(negocio, producto), ids.get(2))), dueno(negocio), null), 200);
        assertThat(principales(haciaAdelante)).containsExactly(ids.get(2));
        assertThat(ordenes(haciaAdelante)).containsExactly(ids.get(2), ids.get(1), ids.getFirst());
        reordenada = haciaAdelante;
        // Lista con ajenos, repetidos o faltantes: 400. Versión desfasada: 409.
        long version = reordenada.get("version").asLong();
        List<Object> casos = List.of(List.of(ids.getFirst(), ids.get(1)), List.of(ids.getFirst(), ids.getFirst(), ids.get(1)),
                List.of(ids.getFirst(), ids.get(1), UUID.randomUUID().toString()), List.of());
        for (Object caso : casos) {
            assertThat(llamar(put("%s/orden".formatted(ruta(negocio, producto))), dueno(negocio), Map.of("orden", caso, "version", version))
                    .getResponse().getStatus()).as(caso.toString()).isEqualTo(400);
        }
        assertThat(llamar(put("%s/orden".formatted(ruta(negocio, producto))), dueno(negocio), "{\"orden\":[]}").getResponse().getStatus())
                .isEqualTo(400);
        assertThat(codigo(llamar(put("%s/orden".formatted(ruta(negocio, producto))), dueno(negocio),
                Map.of("orden", ids, "version", version - 1)), 409)).isEqualTo("VERSION_DESACTUALIZADA");
        // Marcar una foto que no es de este producto: 404.
        assertThat(llamar(put("%s/%s/principal".formatted(ruta(negocio, producto), UUID.randomUUID())), dueno(negocio), null)
                .getResponse().getStatus()).isEqualTo(404);
        assertThat(cuantos("SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s' AND accion IN ('REORDENAR_IMAGENES','MARCAR_IMAGEN_PRINCIPAL') AND resultado = 'ok'"
                .formatted(negocio))).isEqualTo(4);
    }

    private static List<String> principales(JsonNode respuesta) {
        List<String> r = new ArrayList<>();
        respuesta.get("imagenes").forEach(i -> {
            if (i.get("principal").asBoolean()) {
                r.add(i.get("id").asText());
            }
        });
        return r;
    }

    private static List<String> ordenes(JsonNode respuesta) {
        List<String> r = new ArrayList<>();
        respuesta.get("imagenes").forEach(i -> r.add(i.get("id").asText()));
        return r;
    }

    @Test
    void f17_se_puede_borrar_la_unica_foto_de_un_producto_activo() throws Exception {
        UUID negocio = negocio(null);
        String producto = publicado(negocio, 5);
        JsonNode foto = subirBien(negocio, producto, ImagenesDePrueba.jpg(100, 100));
        ok(llamar(delete("%s/%s".formatted(ruta(negocio, producto), foto.get("id").asText())), dueno(negocio), null), 200);
        assertThat(filas(producto)).isZero();
        assertThat(cuantos("SELECT count(*) FROM catalogo.producto WHERE id = '%s' AND estado = 'ACTIVO'".formatted(producto))).isEqualTo(1);
        assertThat(archivosDelNegocio(negocio)).isZero();
        assertThat(listar(negocio, producto).get("imagenes")).isEmpty();
        // Y se puede volver a subir una: arranca de nuevo como principal.
        assertThat(subirBien(negocio, producto, ImagenesDePrueba.jpg(100, 100)).get("principal").asBoolean()).isTrue();
    }

    // ------------------------------------------------------------------ F18 · F19

    @Test
    void f18_la_ficha_publica_trae_las_tres_rutas_por_foto_sin_sesion_y_nunca_ruta_original_ni_costo() throws Exception {
        UUID negocio = negocio(null);
        String producto = publicado(negocio, 5);
        JsonNode a = subirBien(negocio, producto, ImagenesDePrueba.jpg(700, 500));
        subirBien(negocio, producto, ImagenesDePrueba.png(300, 300));
        MvcResult r = mvc.perform(get("/v1/catalogo/productos/%s".formatted(producto))).andReturn();
        JsonNode ficha = ok(r, 200);
        assertThat(ficha.get("id").asText()).isEqualTo(producto);
        JsonNode fotos = ficha.get("imagenes");
        assertThat(fotos).hasSize(2);
        assertThat(fotos.path(0).get("orden").asInt()).isEqualTo(1);
        assertThat(fotos.path(0).get("principal").asBoolean()).isTrue();
        assertThat(fotos.path(0).get("ruta_200").asText()).isEqualTo(a.get("ruta_200").asText());
        assertThat(fotos.path(0).get("ruta_600").asText()).isEqualTo(a.get("ruta_600").asText());
        assertThat(fotos.path(0).get("ruta_1200").asText()).isEqualTo(a.get("ruta_1200").asText());
        String texto = r.getResponse().getContentAsString();
        assertThat(texto).doesNotContain("ruta_original").doesNotContain("costo").doesNotContain("\"stock\"").doesNotContain("bytes");
        assertThat(ficha.get("articulos").path(0).get("disponible").asBoolean()).isTrue();
        // No ACTIVO (borrador, pausado) o de un negocio que no es ACTIVO: 404 idéntico a uno inexistente.
        MvcResult inexistente = mvc.perform(get("/v1/catalogo/productos/%s".formatted(UUID.randomUUID()))).andReturn();
        assertThat(inexistente.getResponse().getStatus()).isEqualTo(404);
        String enBorrador = borrador(negocio);
        subirBien(negocio, enBorrador, ImagenesDePrueba.jpg(100, 100));
        MvcResult noActivo = mvc.perform(get("/v1/catalogo/productos/%s".formatted(enBorrador))).andReturn();
        assertThat(noActivo.getResponse().getStatus()).isEqualTo(404);
        assertThat(noActivo.getResponse().getContentAsString().replaceAll("\"traza\":\"[^\"]*\"", ""))
                .isEqualTo(inexistente.getResponse().getContentAsString().replaceAll("\"traza\":\"[^\"]*\"", ""));
        ponerEstado(negocio, "SUSPENDIDO");
        assertThat(mvc.perform(get("/v1/catalogo/productos/%s".formatted(producto))).andReturn().getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void f19_el_archivo_se_sirve_como_webp_con_nosniff_y_las_rutas_raras_dan_404() throws Exception {
        UUID negocio = negocio(null);
        UUID otro = negocio(null);
        String producto = borrador(negocio);
        JsonNode foto = subirBien(negocio, producto, ImagenesDePrueba.jpg(300, 200));
        String ruta = foto.get("ruta_200").asText();
        MvcResult r = mvc.perform(get("/v1/catalogo/imagenes/%s".formatted(ruta))).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        assertThat(r.getResponse().getContentType()).isEqualTo("image/webp");
        assertThat(r.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(r.getResponse().getHeader("Cache-Control")).contains("immutable");
        assertThat(Files.readAllBytes(CARPETA.resolve(ruta))).isEqualTo(r.getResponse().getContentAsByteArray());
        // Rutas con trucos: todas 404 (nunca 200 ni el contenido de otra cosa).
        String archivo = ruta.substring(ruta.indexOf('/') + 1);
        List<String> malas = List.of(
                "%s/..%%2f%s/%s".formatted(negocio, otro, archivo), "%s/%%2e%%2e".formatted(negocio), "..%%2f%s".formatted(archivo),
                "%s/%s".formatted(otro, archivo), "%s/%s".formatted(negocio, archivo.replace("_200", "_999")),
                "%s/%s.png".formatted(negocio, UUID.randomUUID()), "%s/%s_200.webp".formatted(negocio, UUID.randomUUID()),
                "%s/%s".formatted(negocio.toString().toUpperCase(), archivo), "etc/passwd", "%s/%s%%00.webp".formatted(negocio, archivo));
        for (String mala : malas) {
            int estado = mvc.perform(get("/v1/catalogo/imagenes/%s".formatted(mala))).andReturn().getResponse().getStatus();
            assertThat(estado).as(mala).isIn(400, 404);
            assertThat(estado == 200).isFalse();
        }
        for (String segura : List.of("%s/%s".formatted(otro, archivo), "%s/%s".formatted(negocio, archivo.replace("_200", "_999")),
                "%s/%s_200.webp".formatted(negocio, UUID.randomUUID()))) {
            assertThat(mvc.perform(get("/v1/catalogo/imagenes/%s".formatted(segura))).andReturn().getResponse().getStatus()).as(segura).isEqualTo(404);
        }
        // Un enlace simbólico dentro de la carpeta (con un archivo real detrás) tampoco se sirve.
        Path secreto = Files.createTempFile("secreto-", ".webp");
        secreto.toFile().deleteOnExit();
        Files.writeString(secreto, "contenido que no debe salir");
        UUID falsa = UUID.randomUUID();
        Path enlace = CARPETA.resolve(negocio.toString()).resolve("%s_200.webp".formatted(falsa));
        Files.createSymbolicLink(enlace, secreto);
        MvcResult porEnlace = mvc.perform(get("/v1/catalogo/imagenes/%s/%s_200.webp".formatted(negocio, falsa))).andReturn();
        assertThat(porEnlace.getResponse().getStatus()).isEqualTo(404);
        assertThat(porEnlace.getResponse().getContentAsString()).doesNotContain("contenido que no debe salir");
        Files.deleteIfExists(enlace);
        Files.deleteIfExists(secreto);
        // Y una carpeta de negocio que es un enlace simbólico a otra parte tampoco.
        UUID negocioEnlazado = UUID.randomUUID();
        Path destino = Files.createTempDirectory("fuera-");
        DESECHOS.add(destino);
        Files.copy(CARPETA.resolve(ruta), destino.resolve("%s_200.webp".formatted(falsa)));
        Files.createSymbolicLink(CARPETA.resolve(negocioEnlazado.toString()), destino);
        assertThat(mvc.perform(get("/v1/catalogo/imagenes/%s/%s_200.webp".formatted(negocioEnlazado, falsa))).andReturn().getResponse().getStatus())
                .isEqualTo(404);
    }


    // ------------------------------------------------------------------ revisión: H2

    private long versionDe(UUID negocio, String producto) throws Exception {
        return listar(negocio, producto).get("version").asLong();
    }

    @Test
    void h2_subir_y_borrar_suben_la_version_del_producto_y_quien_leyo_antes_recibe_409() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        long v0 = versionDe(negocio, producto);
        JsonNode a = subirBien(negocio, producto, ImagenesDePrueba.jpg(100, 100));
        long v1 = versionDe(negocio, producto);
        assertThat(v1).as("subir sube la versión").isGreaterThan(v0);
        JsonNode b = subirBien(negocio, producto, ImagenesDePrueba.jpg(110, 100));
        long v2 = versionDe(negocio, producto);
        assertThat(v2).isGreaterThan(v1);
        // Quien leyó con v1 y reordena ahora: 409 aunque la lista sea válida.
        assertThat(codigo(llamar(put("%s/orden".formatted(ruta(negocio, producto))), dueno(negocio),
                Map.of("orden", List.of(b.get("id").asText(), a.get("id").asText()), "version", v1)), 409)).isEqualTo("VERSION_DESACTUALIZADA");
        ok(llamar(delete("%s/%s".formatted(ruta(negocio, producto), a.get("id").asText())), dueno(negocio), null), 200);
        long v3 = versionDe(negocio, producto);
        assertThat(v3).as("borrar sube la versión").isGreaterThan(v2);
        assertThat(codigo(llamar(put("%s/%s/principal".formatted(ruta(negocio, producto), b.get("id").asText())), dueno(negocio),
                Map.of("version", v2)), 409)).isEqualTo("VERSION_DESACTUALIZADA");
    }

    @Test
    void h2_reordenar_sin_version_es_400_aunque_la_lista_sea_valida() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        JsonNode a = subirBien(negocio, producto, ImagenesDePrueba.jpg(100, 100));
        JsonNode b = subirBien(negocio, producto, ImagenesDePrueba.jpg(110, 100));
        MvcResult r = llamar(put("%s/orden".formatted(ruta(negocio, producto))), dueno(negocio),
                Map.of("orden", List.of(b.get("id").asText(), a.get("id").asText())));
        assertThat(r.getResponse().getStatus()).isEqualTo(400);
        assertThat(ordenes(listar(negocio, producto))).containsExactly(a.get("id").asText(), b.get("id").asText());
    }

    @Test
    void h2_una_lista_con_un_id_repetido_y_otro_faltante_es_400_aunque_tenga_los_mismos_ids_distintos() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        String a = subirBien(negocio, producto, ImagenesDePrueba.jpg(100, 100)).get("id").asText();
        String b = subirBien(negocio, producto, ImagenesDePrueba.jpg(110, 100)).get("id").asText();
        long version = versionDe(negocio, producto);
        // [a, a, b]: los ids distintos son EXACTAMENTE los del producto, pero uno viene repetido.
        for (List<String> repetida : List.of(List.of(a, a, b), List.of(a, b, b), List.of(b, a, a))) {
            assertThat(llamar(put("%s/orden".formatted(ruta(negocio, producto))), dueno(negocio),
                    Map.of("orden", repetida, "version", version)).getResponse().getStatus()).as(repetida.toString()).isEqualTo(400);
        }
        assertThat(ordenes(listar(negocio, producto))).containsExactly(a, b);
    }

    @Test
    void h2_la_auditoria_de_reordenar_y_marcar_principal_guarda_antes_distinto_de_despues() throws Exception {
        UUID negocio = negocio(null);
        String producto = borrador(negocio);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ids.add(subirBien(negocio, producto, ImagenesDePrueba.jpg(100 + i, 100)).get("id").asText());
        }
        ok(llamar(put("%s/%s/principal".formatted(ruta(negocio, producto), ids.get(2))), dueno(negocio), null), 200);
        long version = versionDe(negocio, producto);
        ok(llamar(put("%s/orden".formatted(ruta(negocio, producto))), dueno(negocio),
                Map.of("orden", List.of(ids.get(2), ids.get(1), ids.getFirst()), "version", version)), 200);
        String marcar = "SELECT %s FROM catalogo.auditoria WHERE negocio_id = '%s' AND accion = 'MARCAR_IMAGEN_PRINCIPAL'";
        assertThat(EscenarioDeApi.textos(BASE, marcar.formatted("datos_antes->>'principalId'", negocio))).containsExactly(ids.getFirst());
        assertThat(EscenarioDeApi.textos(BASE, marcar.formatted("datos_despues->>'principalId'", negocio))).containsExactly(ids.get(2));
        String reordenar = "SELECT %s FROM catalogo.auditoria WHERE negocio_id = '%s' AND accion = 'REORDENAR_IMAGENES'";
        assertThat(EscenarioDeApi.textos(BASE, reordenar.formatted("datos_antes->'orden'->>0", negocio))).containsExactly(ids.getFirst());
        assertThat(EscenarioDeApi.textos(BASE, reordenar.formatted("datos_despues->'orden'->>0", negocio))).containsExactly(ids.get(2));
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s' AND accion IN ('MARCAR_IMAGEN_PRINCIPAL','REORDENAR_IMAGENES') AND datos_antes::text = datos_despues::text"
                .formatted(negocio))).isZero();
    }

    // ------------------------------------------------------------------ F24 (por la API)

    @Test
    void f24_un_negocio_no_ve_ni_toca_las_fotos_de_otro_por_la_api() throws Exception {
        UUID a = negocio(null);
        UUID b = negocio(null);
        String productoA = borrador(a);
        JsonNode foto = subirBien(a, productoA, ImagenesDePrueba.jpg(100, 100));
        // B pide, borra y reordena las fotos de A con SU propia sesión y la URL de A: 403; con la URL de B y el producto de A: 404.
        assertThat(llamar(get(ruta(a, productoA)), dueno(b), null).getResponse().getStatus()).isEqualTo(403);
        assertThat(llamar(delete("%s/%s".formatted(ruta(a, productoA), foto.get("id").asText())), dueno(b), null).getResponse().getStatus())
                .isEqualTo(403);
        assertThat(llamar(get(ruta(b, productoA)), dueno(b), null).getResponse().getStatus()).isEqualTo(404);
        assertThat(llamar(delete("%s/%s".formatted(ruta(b, productoA), foto.get("id").asText())), dueno(b), null).getResponse().getStatus())
                .isEqualTo(404);
        assertThat(llamar(put("%s/%s/principal".formatted(ruta(b, productoA), foto.get("id").asText())), dueno(b), null).getResponse().getStatus())
                .isEqualTo(404);
        assertThat(filas(productoA)).isEqualTo(1);
        assertThat(archivosDelNegocio(a)).isEqualTo(3);
    }
}
