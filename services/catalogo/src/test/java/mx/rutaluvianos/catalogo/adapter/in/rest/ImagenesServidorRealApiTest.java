package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.ImagenesDePrueba;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * F2 con Tomcat de verdad: los límites del multipart (5 MB por archivo) y del cuerpo de la ruta de fotos los corta el servidor;
 * MockMvc no los ejercita. Además comprueba que el resto de rutas sigue con su tope de 32 KB.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ImagenesServidorRealApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();
    private static final Path CARPETA = carpeta();

    private static Path carpeta() {
        try {
            return Files.createTempDirectory("fotos-real-");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.imagenes.carpeta", CARPETA::toString);
    }

    @AfterAll
    static void apagar() {
        ImagenesDePrueba.borrarRecursivo(CARPETA);
        IDENTIDAD.close();
    }

    @LocalServerPort
    int puerto;

    private final HttpClient cliente = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    private HttpResponse<String> subir(UUID negocio, String producto, String token, byte[] foto) throws Exception {
        String frontera = "----frontera%s".formatted(UUID.randomUUID());
        ByteArrayOutputStream cuerpo = new ByteArrayOutputStream();
        cuerpo.writeBytes(("--%s\r\nContent-Disposition: form-data; name=\"archivo\"; filename=\"f.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n"
                .formatted(frontera)).getBytes(StandardCharsets.UTF_8));
        cuerpo.writeBytes(foto);
        cuerpo.writeBytes("\r\n--%s--\r\n".formatted(frontera).getBytes(StandardCharsets.UTF_8));
        return cliente.send(HttpRequest.newBuilder(URI.create("http://localhost:%d/v1/negocios/%s/productos/%s/imagenes".formatted(puerto, negocio, producto)))
                .header("Authorization", "Bearer %s".formatted(token)).header("Content-Type", "multipart/form-data; boundary=%s".formatted(frontera))
                .POST(HttpRequest.BodyPublishers.ofByteArray(cuerpo.toByteArray())).build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void f2_un_archivo_de_mas_de_cinco_megas_da_413_en_el_servidor_real_y_una_foto_normal_si_entra() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivo(BASE, "Real");
        String token = TokensDePrueba.acceso(PAR, "dueno:%s".formatted(negocio));
        HttpResponse<String> creado = cliente.send(HttpRequest.newBuilder(URI.create("http://localhost:%d/v1/negocios/%s/productos".formatted(puerto, negocio)))
                .header("Authorization", "Bearer %s".formatted(token)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"nombre\":\"Galletas\"}")).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(creado.statusCode()).isEqualTo(201);
        String producto = json.readTree(creado.body()).get("id").asText();

        for (int bytes : new int[] {5 * 1024 * 1024 + 1, 6 * 1024 * 1024, 12 * 1024 * 1024}) {
            HttpResponse<String> r = subir(negocio, producto, token, ImagenesDePrueba.relleno(bytes));
            assertThat(r.statusCode()).as("%d bytes", bytes).isEqualTo(413);
            assertThat(r.headers().firstValue("Content-Type").orElse("")).contains("json");
            assertThat(r.body()).doesNotContain("Exception").doesNotContain("<html");
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.imagen_producto WHERE producto_id = '%s'".formatted(producto))).isZero();
        assertThat(ImagenesDePrueba.archivosEn(CARPETA)).isZero();

        HttpResponse<String> buena = subir(negocio, producto, token, ImagenesDePrueba.jpg(800, 600));
        assertThat(buena.statusCode()).as(buena.body()).isEqualTo(201);
        assertThat(ImagenesDePrueba.archivosEn(CARPETA)).isEqualTo(3);
        // Una foto de más de 32 KB (el tope de las demás rutas) también entra: la ruta de fotos tiene su propio tope.
        java.util.Random azar = new java.util.Random(3);
        java.awt.image.BufferedImage ruido = new java.awt.image.BufferedImage(600, 400, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 400; y++) {
            for (int x = 0; x < 600; x++) {
                ruido.setRGB(x, y, azar.nextInt(0xFFFFFF));
            }
        }
        java.io.ByteArrayOutputStream conRuido = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(ruido, "jpeg", conRuido);
        assertThat(conRuido.size()).isGreaterThan(100 * 1024);
        HttpResponse<String> mediana = subir(negocio, producto, token, conRuido.toByteArray());
        assertThat(mediana.statusCode()).as(mediana.body()).isEqualTo(201);
        assertThat(ImagenesDePrueba.archivosEn(CARPETA)).isEqualTo(6);

        // Las demás rutas siguen con su tope pequeño: un JSON de 100 KB sigue siendo 413.
        HttpResponse<String> grande = cliente.send(HttpRequest.newBuilder(URI.create("http://localhost:%d/v1/negocios/%s/productos".formatted(puerto, negocio)))
                .header("Authorization", "Bearer %s".formatted(token)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"nombre\":\"%s\"}".formatted("a".repeat(100 * 1024)))).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(grande.statusCode()).isEqualTo(413);
        // Y un multipart de fotos a OTRA ruta tampoco pasa el tope pequeño.
        HttpResponse<String> otraRuta = cliente.send(HttpRequest.newBuilder(URI.create("http://localhost:%d/v1/negocios/%s/productos/%s/publicar".formatted(puerto, negocio, producto)))
                .header("Authorization", "Bearer %s".formatted(token)).header("Content-Type", "application/octet-stream")
                .POST(HttpRequest.BodyPublishers.ofByteArray(new byte[200 * 1024])).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(otraRuta.statusCode()).isEqualTo(413);
    }
}
