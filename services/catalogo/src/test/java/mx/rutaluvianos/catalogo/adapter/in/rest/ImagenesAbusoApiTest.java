package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.adapter.out.almacenamiento.AlmacenDeImagenesEnDisco;
import mx.rutaluvianos.catalogo.application.port.salida.AlmacenDeImagenes;
import mx.rutaluvianos.catalogo.application.soporte.AlmacenamientoNoDisponible;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.ImagenesDePrueba;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/**
 * Fotos bajo abuso (docs/90): F2 (más de 5 MB), F8 (bombas de píxeles), F16 y F25 (concurrencia exacta), F21 (la auditoría falla:
 * la operación se cancela y los archivos se borran) y F22 (el almacenamiento falla a mitad de la escritura).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ImagenesAbusoApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final Par PAR = TokensDePrueba.nuevoPar();
    private static final Path CARPETA = carpetaTemporal();
    /** Cuántas escrituras dejar pasar antes de fallar (−1 = no fallar). */
    private static final AtomicInteger FALLAR_EN = new AtomicInteger(-1);
    private static final AtomicInteger ESCRITURAS = new AtomicInteger();

    private static Path carpetaTemporal() {
        try {
            return Files.createTempDirectory("fotos-abuso-");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** El almacenamiento de verdad, pero que puede fallar a la N-ésima escritura (disco lleno a mitad de la foto). */
    @TestConfiguration
    static class AlmacenQueFalla {
        @Bean
        @Primary
        AlmacenDeImagenes almacenQueFalla() {
            AlmacenDeImagenesEnDisco real = new AlmacenDeImagenesEnDisco(CARPETA);
            return new AlmacenDeImagenes() {
                @Override
                public void guardar(String ruta, byte[] contenido) {
                    int numero = ESCRITURAS.getAndIncrement();
                    if (FALLAR_EN.get() >= 0 && numero >= FALLAR_EN.get()) {
                        throw new AlmacenamientoNoDisponible();
                    }
                    real.guardar(ruta, contenido);
                }

                @Override
                public void eliminar(String ruta) {
                    real.eliminar(ruta);
                }

                @Override
                public java.util.Optional<byte[]> leer(String ruta) {
                    return real.leer(ruta);
                }
            };
        }
    }

    @org.springframework.context.annotation.Import(AlmacenQueFalla.class)
    static class Marca {
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.jwt.jwks-cache-ttl", () -> "PT1H");
        registro.add("rutaluvianos.imagenes.carpeta", CARPETA::toString);
        registro.add("rutaluvianos.imagenes.decodificaciones-simultaneas", () -> "2");
        registro.add("rutaluvianos.imagenes.espera-maxima", () -> "PT60S");
    }

    @AfterAll
    static void apagar() {
        ImagenesDePrueba.borrarRecursivo(CARPETA);
        IDENTIDAD.close();
    }

    @AfterEach
    void repararTodo() {
        FALLAR_EN.set(-1);
        EscenarioDeApi.ejecutar(BASE, "DROP TRIGGER IF EXISTS trg_romper_auditoria ON catalogo.auditoria",
                "DROP FUNCTION IF EXISTS catalogo.romper_auditoria()");
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    // ------------------------------------------------------------------ ayudas

    private static String dueno(UUID negocio) {
        return "Bearer %s".formatted(TokensDePrueba.acceso(PAR, "dueno:%s".formatted(negocio)));
    }

    private static UUID negocio(Integer maxFotos) {
        UUID id = EscenarioDeApi.crearNegocioActivo(BASE, "Abuso %s".formatted(UUID.randomUUID().toString().substring(0, 8)));
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.limite_de_plan_negocio SET max_fotos = %s WHERE negocio_id = '%s'"
                .formatted(maxFotos == null ? "NULL" : maxFotos, id));
        return id;
    }

    private static String ruta(UUID negocio, String producto) {
        return "/v1/negocios/%s/productos/%s/imagenes".formatted(negocio, producto);
    }

    private String producto(UUID negocio) throws Exception {
        MvcResult r = mvc.perform(post("/v1/negocios/%s/productos".formatted(negocio)).header("Authorization", dueno(negocio))
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Galletas\"}")).andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("id").asText();
    }

    private MvcResult subir(UUID negocio, String producto, byte[] bytes) throws Exception {
        return mvc.perform(multipart(ruta(negocio, producto)).file(new MockMultipartFile("archivo", "f.jpg", "image/jpeg", bytes))
                .header("Authorization", dueno(negocio))).andReturn();
    }

    private JsonNode subirBien(UUID negocio, String producto, byte[] bytes) throws Exception {
        MvcResult r = subir(negocio, producto, bytes);
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(201);
        return json.readTree(r.getResponse().getContentAsString());
    }

    private MvcResult llamar(MockHttpServletRequestBuilder peticion, UUID negocio, Object cuerpo) throws Exception {
        peticion.header("Authorization", dueno(negocio));
        if (cuerpo != null) {
            peticion.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo));
        }
        return mvc.perform(peticion).andReturn();
    }

    private static long filas(String producto) {
        return EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.imagen_producto WHERE producto_id = '%s'".formatted(producto));
    }

    private static long archivos(UUID negocio) {
        return ImagenesDePrueba.archivosEn(CARPETA.resolve(negocio.toString()));
    }

    /** Un JPG de ruido (casi incomprimible): de varios MB y pocos megapíxeles. */
    private static byte[] jpgPesado() {
        BufferedImage imagen = new BufferedImage(2400, 1800, BufferedImage.TYPE_INT_RGB);
        Random azar = new Random(7);
        for (int y = 0; y < imagen.getHeight(); y++) {
            for (int x = 0; x < imagen.getWidth(); x++) {
                imagen.setRGB(x, y, azar.nextInt(0xFFFFFF));
            }
        }
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            ImageIO.write(imagen, "jpeg", salida);
            return salida.toByteArray();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ F2

    @Test
    void f2_mas_de_cinco_megas_da_413_y_no_se_guarda_nada() throws Exception {
        UUID negocio = negocio(null);
        String producto = producto(negocio);
        MvcResult r = subir(negocio, producto, ImagenesDePrueba.relleno(5 * 1024 * 1024 + 1));
        assertThat(r.getResponse().getStatus()).isEqualTo(413);
        assertThat(json.readTree(r.getResponse().getContentAsString()).get("codigo").asText()).isEqualTo("IMAGEN_DEMASIADO_GRANDE");
        assertThat(filas(producto)).isZero();
        assertThat(archivos(negocio)).isZero();
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s' AND accion = 'SUBIR_IMAGEN' AND resultado = 'ok'"
                .formatted(negocio))).isZero();
        // Justo en el tope (5 MB exactos) NO se rechaza por peso: lo rechaza el formato (basura con firma de JPG), no el tamaño.
        MvcResult enElTope = subir(negocio, producto, ImagenesDePrueba.relleno(5 * 1024 * 1024));
        assertThat(enElTope.getResponse().getStatus()).isEqualTo(400);
    }

    // ------------------------------------------------------------------ F8

    @Test
    void f8_las_bombas_de_pixeles_se_cortan_antes_de_decodificar_y_sin_agotar_el_servicio() throws Exception {
        UUID negocio = negocio(null);
        String producto = producto(negocio);
        long antes = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        List<byte[]> bombas = List.of(
                ImagenesDePrueba.pngQueDiceMedir(60_000, 60_000),      // 3,600 megapíxeles
                ImagenesDePrueba.pngQueDiceMedir(8_001, 10),           // un lado de más
                ImagenesDePrueba.pngQueDiceMedir(10, 8_001),
                ImagenesDePrueba.pngQueDiceMedir(7_000, 6_000),        // 42 megapíxeles con lados válidos
                ImagenesDePrueba.pngQueDiceMedir(Integer.MAX_VALUE, Integer.MAX_VALUE));
        long inicio = System.nanoTime();
        for (byte[] bomba : bombas) {
            assertThat(bomba.length).isLessThan(2_000);
            MvcResult r = subir(negocio, producto, bomba);
            assertThat(r.getResponse().getStatus()).isIn(400, 413);
            assertThat(r.getResponse().getStatus()).isNotEqualTo(500);
        }
        MvcResult porLado = subir(negocio, producto, ImagenesDePrueba.pngQueDiceMedir(60_000, 60_000));
        assertThat(porLado.getResponse().getStatus()).isEqualTo(413);
        assertThat((System.nanoTime() - inicio) / 1_000_000).as("se cortan al leer la cabecera: milisegundos, no segundos").isLessThan(5_000);
        // Un JPG que dice medir 65,000 x 65,000 en su cabecera SOF.
        byte[] jpg = ImagenesDePrueba.jpg(16, 16);
        for (int i = 0; i + 9 < jpg.length; i++) {
            if ((jpg[i] & 0xFF) == 0xFF && (jpg[i + 1] & 0xFF) == 0xC0) {
                jpg[i + 5] = (byte) 0xFD;
                jpg[i + 6] = (byte) 0xE8;
                jpg[i + 7] = (byte) 0xFD;
                jpg[i + 8] = (byte) 0xE8;
                break;
            }
        }
        assertThat(subir(negocio, producto, jpg).getResponse().getStatus()).isEqualTo(413);
        // Dimensiones en cero o archivo sin cabecera de medidas: 400, nunca 500.
        assertThat(subir(negocio, producto, ImagenesDePrueba.pngQueDiceMedir(0, 0)).getResponse().getStatus()).isEqualTo(400);
        assertThat(filas(producto)).isZero();
        assertThat(archivos(negocio)).isZero();
        long despues = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        assertThat(despues - antes).as("sin reservar memoria para los píxeles anunciados").isLessThan(512L * 1024 * 1024);
        // El servicio sigue respondiendo y una foto buena entra.
        subirBien(negocio, producto, ImagenesDePrueba.jpg(200, 200));
    }

    @Test
    void f8_una_foto_en_el_limite_de_8000_px_de_lado_y_menos_de_40_megapixeles_si_se_acepta() throws Exception {
        UUID negocio = negocio(null);
        String producto = producto(negocio);
        // 8,000 x 100 (0.8 MP): lado exacto del límite; barato de generar y decodificar.
        JsonNode foto = subirBien(negocio, producto, ImagenesDePrueba.png(8_000, 100));
        assertThat(foto.get("ruta_1200").asText()).endsWith("_1200.webp");
    }

    // ------------------------------------------------------------------ F16

    @Test
    void f16_ocho_subidas_pesadas_a_la_vez_con_limite_de_tres_dan_exactamente_3_creadas_y_5_conflictos() throws Exception {
        UUID negocio = negocio(3);
        String producto = producto(negocio);
        byte[] pesada = jpgPesado();
        assertThat(pesada.length).as("la foto de prueba pesa varios MB").isGreaterThan(2 * 1024 * 1024).isLessThan(5 * 1024 * 1024);
        List<Integer> estados = lanzarAlMismoTiempo(8, i -> subir(negocio, producto, pesada).getResponse().getStatus());
        assertThat(estados).filteredOn(e -> e == 201).hasSize(3);
        assertThat(estados).filteredOn(e -> e == 409).hasSize(5);
        assertThat(estados).doesNotContain(500, 503);
        assertThat(filas(producto)).isEqualTo(3);
        assertThat(archivos(negocio)).as("ningún archivo huérfano").isEqualTo(9);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT orden || ':' || principal FROM catalogo.imagen_producto WHERE producto_id = '%s' ORDER BY orden"
                .formatted(producto))).containsExactly("1:true", "2:false", "3:false");
        assertThat(mvc.perform(get(ruta(negocio, producto)).header("Authorization", dueno(negocio))).andReturn().getResponse().getStatus())
                .as("el servicio sigue respondiendo").isEqualTo(200);
    }

    // ------------------------------------------------------------------ F25

    @Test
    void f25_subidas_simultaneas_al_mismo_producto_reciben_cada_una_un_orden_distinto_sin_500() throws Exception {
        for (int ronda = 0; ronda < 4; ronda++) {
            UUID negocio = negocio(null);
            String producto = producto(negocio);
            List<Integer> estados = lanzarAlMismoTiempo(5, i -> subir(negocio, producto, ImagenesDePrueba.png(300 + i, 200)).getResponse().getStatus());
            assertThat(estados).as("ronda %d", ronda).containsOnly(201);
            assertThat(EscenarioDeApi.textos(BASE, "SELECT orden::text FROM catalogo.imagen_producto WHERE producto_id = '%s' ORDER BY orden"
                    .formatted(producto))).containsExactly("1", "2", "3", "4", "5");
            assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.imagen_producto WHERE producto_id = '%s' AND principal"
                    .formatted(producto))).isEqualTo(1);
            assertThat(archivos(negocio)).isEqualTo(15);
        }
    }

    @Test
    void f25_una_subida_y_un_borrado_a_la_vez_dejan_el_orden_consecutivo() throws Exception {
        UUID negocio = negocio(null);
        String producto = producto(negocio);
        JsonNode primera = subirBien(negocio, producto, ImagenesDePrueba.jpg(100, 100));
        subirBien(negocio, producto, ImagenesDePrueba.jpg(110, 100));
        List<Integer> estados = lanzarAlMismoTiempo(4, i -> i == 0
                ? llamar(delete("%s/%s".formatted(ruta(negocio, producto), primera.get("id").asText())), negocio, null).getResponse().getStatus()
                : subir(negocio, producto, ImagenesDePrueba.jpg(120 + i, 100)).getResponse().getStatus());
        assertThat(estados).doesNotContain(500);
        List<String> ordenes = EscenarioDeApi.textos(BASE, "SELECT orden::text FROM catalogo.imagen_producto WHERE producto_id = '%s' ORDER BY orden".formatted(producto));
        for (int i = 0; i < ordenes.size(); i++) {
            assertThat(ordenes.get(i)).isEqualTo(String.valueOf(i + 1));
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.imagen_producto WHERE producto_id = '%s' AND principal".formatted(producto)))
                .isEqualTo(1);
        assertThat(archivos(negocio)).isEqualTo(filas(producto) * 3);
    }

    private static <T> List<T> lanzarAlMismoTiempo(int cuantas, ConIndice<T> trabajo) throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(cuantas);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<T>> futuros = new ArrayList<>();
        try {
            for (int i = 0; i < cuantas; i++) {
                int numero = i;
                Callable<T> tarea = () -> {
                    salida.await();
                    return trabajo.hacer(numero);
                };
                futuros.add(hilos.submit(tarea));
            }
            salida.countDown();
            List<T> resultados = new ArrayList<>();
            for (Future<T> f : futuros) {
                resultados.add(f.get());
            }
            return resultados;
        } finally {
            hilos.shutdownNow();
        }
    }

    @FunctionalInterface
    private interface ConIndice<T> {
        T hacer(int i) throws Exception;
    }


    // ------------------------------------------------------------------ revisión H2c

    @Test
    void h2c_reordenar_marcar_principal_borrar_y_subir_esperan_el_candado_del_negocio() throws Exception {
        UUID negocio = negocio(null);
        String producto = producto(negocio);
        JsonNode a = subirBien(negocio, producto, ImagenesDePrueba.jpg(100, 100));
        JsonNode b = subirBien(negocio, producto, ImagenesDePrueba.jpg(110, 100));
        long version = EscenarioDeApi.contar(BASE, "SELECT version FROM catalogo.producto WHERE id = '%s'".formatted(producto));
        List<Callable<Integer>> operaciones = List.of(
                () -> llamar(put("%s/orden".formatted(ruta(negocio, producto))), negocio,
                        Map.of("orden", List.of(b.get("id").asText(), a.get("id").asText()), "version", version)).getResponse().getStatus(),
                () -> llamar(put("%s/%s/principal".formatted(ruta(negocio, producto), b.get("id").asText())), negocio, null).getResponse().getStatus(),
                () -> subir(negocio, producto, ImagenesDePrueba.jpg(120, 100)).getResponse().getStatus(),
                () -> llamar(delete("%s/%s".formatted(ruta(negocio, producto), a.get("id").asText())), negocio, null).getResponse().getStatus());
        for (Callable<Integer> operacion : operaciones) {
            ExecutorService hilo = Executors.newSingleThreadExecutor();
            try (java.sql.Connection c = PostgresDePrueba.superusuario(BASE)) {
                // Otra transacción tiene el candado del negocio (como si otra subida estuviera en curso).
                c.setAutoCommit(false);
                try (java.sql.Statement s = c.createStatement()) {
                    s.execute("SELECT 1 FROM catalogo.negocio WHERE id = '%s' FOR UPDATE".formatted(negocio));
                }
                Future<Integer> pedido = hilo.submit(operacion);
                org.assertj.core.api.Assertions.assertThatThrownBy(() -> pedido.get(2, java.util.concurrent.TimeUnit.SECONDS))
                        .as("la operación espera el candado del negocio").isInstanceOf(java.util.concurrent.TimeoutException.class);
                c.commit();
                assertThat(pedido.get(30, java.util.concurrent.TimeUnit.SECONDS)).isIn(200, 201, 409);
            } finally {
                hilo.shutdownNow();
            }
        }
    }

    // ------------------------------------------------------------------ F21

    private static final String ROMPER_AUDITORIA = """
            CREATE FUNCTION catalogo.romper_auditoria() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN RAISE EXCEPTION 'auditoria rota a proposito'; END $$;
            CREATE TRIGGER trg_romper_auditoria BEFORE INSERT ON catalogo.auditoria
                FOR EACH ROW EXECUTE FUNCTION catalogo.romper_auditoria();
            """;

    @Test
    void f21_si_la_auditoria_falla_subir_borrar_reordenar_y_marcar_se_cancelan_y_los_archivos_se_limpian(CapturedOutput salida)
            throws Exception {
        UUID negocio = negocio(null);
        String producto = producto(negocio);
        JsonNode a = subirBien(negocio, producto, ImagenesDePrueba.jpg(100, 100));
        JsonNode b = subirBien(negocio, producto, ImagenesDePrueba.jpg(120, 100));
        long versionAntes = EscenarioDeApi.contar(BASE, "SELECT version FROM catalogo.producto WHERE id = '%s'".formatted(producto));
        long auditoriasAntes = EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s'".formatted(negocio));
        EscenarioDeApi.ejecutar(BASE, ROMPER_AUDITORIA);

        List<MvcResult> intentos = new ArrayList<>();
        intentos.add(subir(negocio, producto, ImagenesDePrueba.jpg(140, 100)));
        intentos.add(llamar(delete("%s/%s".formatted(ruta(negocio, producto), a.get("id").asText())), negocio, null));
        intentos.add(llamar(put("%s/orden".formatted(ruta(negocio, producto))), negocio,
                Map.of("orden", List.of(b.get("id").asText(), a.get("id").asText()), "version", versionAntes)));
        intentos.add(llamar(put("%s/%s/principal".formatted(ruta(negocio, producto), b.get("id").asText())), negocio, null));
        for (MvcResult r : intentos) {
            assertThat(r.getResponse().getStatus()).isEqualTo(500);
            assertThat(r.getResponse().getContentAsString()).contains("ERROR_INTERNO").doesNotContain("auditoria rota")
                    .doesNotContain(".webp").doesNotContain("catalogo.");
        }
        assertThat(filas(producto)).isEqualTo(2);
        assertThat(archivos(negocio)).as("la subida cancelada no deja archivos; la borrada no pierde los suyos").isEqualTo(6);
        for (String campo : List.of("ruta_200", "ruta_600", "ruta_1200")) {
            assertThat(Files.exists(CARPETA.resolve(a.get(campo).asText()))).isTrue();
        }
        assertThat(EscenarioDeApi.textos(BASE, "SELECT orden || ':' || principal FROM catalogo.imagen_producto WHERE producto_id = '%s' ORDER BY orden"
                .formatted(producto))).containsExactly("1:true", "2:false");
        assertThat(EscenarioDeApi.contar(BASE, "SELECT version FROM catalogo.producto WHERE id = '%s'".formatted(producto))).isEqualTo(versionAntes);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(auditoriasAntes);
        assertThat(salida.getAll()).doesNotContain("auditoria rota").doesNotContain("Bearer ");
    }

    @Test
    void f21_reparada_la_auditoria_cada_operacion_deja_su_rastro_sin_contenido_ni_nombre_original() throws Exception {
        UUID negocio = negocio(null);
        String producto = producto(negocio);
        MvcResult subida = mvc.perform(multipart(ruta(negocio, producto))
                .file(new MockMultipartFile("archivo", "MI-NOMBRE-SECRETO-ORIGINAL.jpg", "image/jpeg", ImagenesDePrueba.jpgConExif(300, 200, 1)))
                .header("Authorization", dueno(negocio))).andReturn();
        assertThat(subida.getResponse().getStatus()).isEqualTo(201);
        JsonNode a = json.readTree(subida.getResponse().getContentAsString());
        JsonNode b = subirBien(negocio, producto, ImagenesDePrueba.jpg(120, 100));
        long version = EscenarioDeApi.contar(BASE, "SELECT version FROM catalogo.producto WHERE id = '%s'".formatted(producto));
        assertThat(llamar(put("%s/%s/principal".formatted(ruta(negocio, producto), b.get("id").asText())), negocio, null).getResponse().getStatus()).isEqualTo(200);
        long version2 = EscenarioDeApi.contar(BASE, "SELECT version FROM catalogo.producto WHERE id = '%s'".formatted(producto));
        assertThat(llamar(put("%s/orden".formatted(ruta(negocio, producto))), negocio,
                Map.of("orden", List.of(b.get("id").asText(), a.get("id").asText()), "version", version2)).getResponse().getStatus()).isEqualTo(200);
        assertThat(llamar(delete("%s/%s".formatted(ruta(negocio, producto), a.get("id").asText())), negocio, null).getResponse().getStatus()).isEqualTo(200);
        assertThat(version2).isGreaterThan(version);
        for (String accion : List.of("SUBIR_IMAGEN", "MARCAR_IMAGEN_PRINCIPAL", "REORDENAR_IMAGENES", "BORRAR_IMAGEN")) {
            assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s' AND accion = '%s' AND resultado = 'ok' AND entidad = 'imagen_producto'"
                    .formatted(negocio, accion))).as(accion).isGreaterThanOrEqualTo(1);
        }
        String todo = String.join("\n", EscenarioDeApi.textos(BASE, "SELECT coalesce(datos_antes::text, '') || coalesce(datos_despues::text, '') || coalesce(user_agent, '') FROM catalogo.auditoria WHERE negocio_id = '%s'"
                .formatted(negocio)));
        assertThat(todo).doesNotContain("MI-NOMBRE-SECRETO").doesNotContain(".webp").doesNotContain("RIFF").doesNotContain("Exif")
                .doesNotContain(ImagenesDePrueba.MODELO_DE_CELULAR).doesNotContain(ImagenesDePrueba.COORDENADA);
        assertThat(todo).contains("cantidadDeFotos");
        // El borrado de la foto 'a' dejó su rastro con su id y los tamaños en bytes de la subida.
        assertThat(EscenarioDeApi.textos(BASE, "SELECT datos_despues::text FROM catalogo.auditoria WHERE negocio_id = '%s' AND accion = 'SUBIR_IMAGEN' ORDER BY creado_en LIMIT 1"
                .formatted(negocio)).getFirst()).contains(a.get("id").asText()).contains("bytesDe200").contains("bytesDe1200");
    }

    // ------------------------------------------------------------------ F22

    @Test
    void f22_si_el_almacenamiento_falla_a_mitad_de_la_escritura_no_queda_fila_ni_archivos_y_el_error_es_generico(CapturedOutput salida)
            throws Exception {
        UUID negocio = negocio(null);
        String producto = producto(negocio);
        // Deja pasar la primera escritura y falla la segunda: el 200 ya escrito tiene que desaparecer.
        for (int cuantas : new int[] {0, 1, 2}) {
            ESCRITURAS.set(0);
            FALLAR_EN.set(cuantas);
            MvcResult r = subir(negocio, producto, ImagenesDePrueba.jpg(300, 300));
            assertThat(r.getResponse().getStatus()).as("falla en la escritura %d", cuantas).isEqualTo(503);
            String cuerpo = r.getResponse().getContentAsString();
            assertThat(cuerpo).contains("SERVICIO_NO_DISPONIBLE").doesNotContain(CARPETA.toString()).doesNotContain("/tmp")
                    .doesNotContain(".webp").doesNotContain("Exception").doesNotContain("at mx.");
            assertThat(filas(producto)).isZero();
            assertThat(archivos(negocio)).isZero();
            assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s' AND accion = 'SUBIR_IMAGEN' AND resultado = 'ok'"
                    .formatted(negocio))).isZero();
        }
        assertThat(salida.getAll()).doesNotContain(CARPETA.toString());
        FALLAR_EN.set(-1);
        subirBien(negocio, producto, ImagenesDePrueba.jpg(300, 300));
        assertThat(archivos(negocio)).isEqualTo(3);
    }
}
