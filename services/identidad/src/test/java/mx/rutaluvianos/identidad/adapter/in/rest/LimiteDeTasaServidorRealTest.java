package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import mx.rutaluvianos.identidad.AplicacionIdentidad;

/**
 * H-05: con un servidor real (Tomcat en un puerto, sin MockMvc, que no normaliza rutas como el contenedor)
 * las variantes de la ruta ({@code ;jsessionid=...}, doble barra, barra final) cuentan para el mismo tope.
 */
@SpringBootTest(classes = AplicacionIdentidad.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "rutaluvianos.limite-de-tasa.por-ip.maximo=3",
                "rutaluvianos.limite-de-tasa.por-ip.ventana=PT10M"})
@Testcontainers(disabledWithoutDocker = true)
class LimiteDeTasaServidorRealTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("rutaluvianos")
                    .withUsername("rutaluvianos")
                    .withPassword("rutaluvianos_dev");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", POSTGRES::getUsername);
        registro.add("spring.datasource.password", POSTGRES::getPassword);
        registro.add("spring.flyway.schemas", () -> "identidad");
        registro.add("spring.flyway.default-schema", () -> "identidad");
        registro.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registro.add("spring.jpa.open-in-view", () -> "false");
        registro.add("rutaluvianos.jwt.clave-privada", ClavesDeJwtDePrueba::pem);
    }

    @LocalServerPort
    private int puerto;

    private int post(String rutaCruda, int n) throws Exception {
        String cuerpo = "{\"correo\":\"nadie%d@correo.com\",\"contrasena\":\"no-es-esta\",\"recordarme\":false,\"dispositivo\":\"P\"}"
                .formatted(n);
        HttpRequest peticion = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + rutaCruda))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(cuerpo)).build();
        return HttpClient.newHttpClient().send(peticion, HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    @Test
    @DisplayName("H-05 [abuso]: /v1/sesiones;jsessionid=abc, //v1/sesiones y /v1/sesiones/ cuentan para el mismo tope: la cuarta, normal, da 429; y las variantes tras el tope también")
    void variantesDeRutaQuedanLimitadas() throws Exception {
        int a = post("/v1/sesiones;jsessionid=abc", 1);
        int b = post("//v1/sesiones", 2);
        int c = post("/v1/sesiones/", 3);
        assertNotEquals(429, a, "la primera variante aún cabe");
        assertNotEquals(429, b);
        assertNotEquals(429, c);

        assertEquals(429, post("/v1/sesiones", 4), "las variantes sí se contaron");
        assertEquals(429, post("/v1/sesiones;jsessionid=abc", 5));
        assertEquals(429, post("//v1/sesiones", 6));
        assertEquals(429, post("/v1/sesiones/", 7));
        assertEquals(429, post("/v1/sesiones;x=1/", 8));
    }
}
