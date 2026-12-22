package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/** Pruebas con Tomcat de verdad (puerto aleatorio): lo que corta el servidor antes de llegar a los filtros de Spring. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ServidorRealApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @LocalServerPort
    int puerto;

    private final HttpClient cliente = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    private HttpResponse<String> pedir(String bearer) throws Exception {
        return cliente.send(HttpRequest.newBuilder(URI.create("http://localhost:%d/v1/negocios/%s/productos"
                .formatted(puerto, UUID.randomUUID()))).header("Authorization", bearer).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void un_token_de_100_kb_recibe_400_en_formato_rfc7807_y_no_html() throws Exception {
        HttpResponse<String> r = pedir("Bearer %s".formatted("a".repeat(100 * 1024)));
        assertThat(r.statusCode()).isEqualTo(400);
        assertThat(r.headers().firstValue("content-type").orElse("")).startsWith("application/problem+json");
        JsonNode cuerpo = json.readTree(r.body());
        assertThat(cuerpo.get("codigo").asText()).isEqualTo("PETICION_INVALIDA");
        assertThat(cuerpo.get("traza").asText()).matches("[0-9a-f]{8}");
        assertThat(r.body()).doesNotContainIgnoringCase("<html");
    }

    private HttpResponse<String> postear(java.net.http.HttpRequest.BodyPublisher cuerpo, UUID negocio) throws Exception {
        return cliente.send(HttpRequest.newBuilder(URI.create("http://localhost:%d/v1/negocios/%s/productos".formatted(puerto, negocio)))
                .header("Authorization", "Bearer %s".formatted(TokensDePrueba.acceso(PAR, "dueno:%s".formatted(negocio))))
                .header("Content-Type", "application/json").POST(cuerpo).build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void un_cuerpo_con_content_length_mayor_al_tope_es_413_en_rfc7807() throws Exception {
        String grande = "{\"nombre\":\"%s\"}".formatted("a".repeat(100 * 1024));
        HttpResponse<String> r = postear(HttpRequest.BodyPublishers.ofString(grande), UUID.randomUUID());
        assertThat(r.statusCode()).isEqualTo(413);
        assertThat(r.headers().firstValue("content-type").orElse("")).startsWith("application/problem+json");
        assertThat(json.readTree(r.body()).get("codigo").asText()).isEqualTo("CUERPO_DEMASIADO_GRANDE");
    }

    @Test
    void un_cuerpo_que_llega_por_partes_y_pasa_el_tope_tambien_es_413() throws Exception {
        String grande = "{\"nombre\":\"%s\"}".formatted("a".repeat(100 * 1024));
        HttpResponse<String> r = postear(HttpRequest.BodyPublishers.fromPublisher(
                HttpRequest.BodyPublishers.ofString(grande)), UUID.randomUUID());
        assertThat(r.statusCode()).isEqualTo(413);
        assertThat(json.readTree(r.body()).get("codigo").asText()).isEqualTo("CUERPO_DEMASIADO_GRANDE");
    }

    @Test
    void un_cuerpo_normal_pasa_el_tope() throws Exception {
        UUID negocio = UUID.randomUUID();
        HttpResponse<String> r = postear(HttpRequest.BodyPublishers.ofString("{\"nombre\":\"Tortillas\"}"), negocio);
        assertThat(r.statusCode()).as("pasa el tope y llega al caso de uso: el negocio no existe").isEqualTo(404);
    }
}
