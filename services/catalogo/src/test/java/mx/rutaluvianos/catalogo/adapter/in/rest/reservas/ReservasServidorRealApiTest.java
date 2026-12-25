package mx.rutaluvianos.catalogo.adapter.in.rest.reservas;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import mx.rutaluvianos.catalogo.soporte.ClienteInterno;
import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * RV21 (docs/94) con Tomcat de verdad: las rutas {@code /interno/**} no se alcanzan por el camino público ni con variantes de la
 * ruta (mayúsculas, barra final, {@code ;x=1}, {@code %2e}, doble barra) sin la credencial de servicio, y tampoco aparecen en
 * ninguna documentación pública. Las variantes tampoco ejecutan nada con una credencial buena: la ruta correcta es una sola.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReservasServidorRealApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);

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

    private HttpResponse<String> enviar(String metodo, String rutaCruda, String autorizacion, String cuerpo) throws Exception {
        HttpRequest.Builder peticion = HttpRequest.newBuilder(URI.create("http://localhost:%d%s".formatted(puerto, rutaCruda)))
                .method(metodo, cuerpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(cuerpo));
        if (cuerpo != null) {
            peticion.header("Content-Type", "application/json");
        }
        if (autorizacion != null) {
            peticion.header("Authorization", autorizacion);
        }
        return cliente.send(peticion.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static final List<String> VARIANTES = List.of("/interno/reservas/", "/INTERNO/reservas", "/interno/RESERVAS", "/Interno/Reservas",
            "/interno;x=1/reservas", "/interno/reservas;x=1", "/interno/%2e/reservas", "/interno/%2E/reservas",
            "/interno/%2e%2e/interno/reservas", "/interno/../interno/reservas", "//interno/reservas", "/interno//reservas",
            "/interno/reservas//", "/interno/reservas%2f", "/interno%2freservas", "/interno/reservas%00", "/interno/reservas.json",
            "/v1/interno/reservas", "/v1/reservas", "/v1/catalogo/reservas", "/v1/catalogo/interno/reservas", "/api/interno/reservas");

    @Test
    void rv21_ninguna_variante_de_la_ruta_ejecuta_la_operacion_sin_credencial_de_servicio_ni_con_la_de_una_persona() throws Exception {
        UUID negocio = DATOS.negocioActivo("Variantes %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        UUID articulo = DATOS.articulo(negocio, producto, "Pieza", "5.00", 5, 0);
        String cuerpo = ClienteInterno.cuerpo(UUID.randomUUID(), articulo, 1);
        String persona = "Bearer %s".formatted(TokensDePrueba.acceso(PAR, UUID.randomUUID(), "admin"));
        String servicio = "Bearer %s".formatted(TokensDePrueba.servicio(PAR, "pedidos"));

        for (String ruta : VARIANTES) {
            for (String autorizacion : java.util.Arrays.asList(null, persona)) {
                HttpResponse<String> r = enviar("POST", ruta, autorizacion, cuerpo);
                assertThat(r.statusCode()).as("%s con %s", ruta, autorizacion == null ? "nada" : "token de persona").isBetween(400, 499);
            }
            // Con la credencial buena, una variante no ejecuta nada: solo la ruta exacta lo hace.
            HttpResponse<String> conServicio = enviar("POST", ruta, servicio, cuerpo);
            assertThat(conServicio.statusCode()).as("%s con credencial de servicio", ruta).isBetween(400, 499);
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.reserva_stock WHERE negocio_id = '%s'".formatted(negocio))).isZero();
        assertThat(EscenarioDeApi.textos(BASE, "SELECT stock || '/' || stock_reservado FROM catalogo.articulo WHERE id = '%s'".formatted(articulo)))
                .containsExactly("5/0");

        // La ruta exacta, con la credencial buena, sí funciona (la prueba de que lo de arriba no es un servidor roto).
        HttpResponse<String> exacta = enviar("POST", "/interno/reservas", servicio, cuerpo);
        assertThat(exacta.statusCode()).as(exacta.body()).isEqualTo(201);
    }

    @Test
    void rv21_las_otras_rutas_internas_tampoco_se_alcanzan_por_variantes_ni_con_otro_metodo() throws Exception {
        UUID reserva = UUID.randomUUID();
        for (String ruta : List.of("/interno/reservas/%s/consumir/".formatted(reserva), "/INTERNO/reservas/%s/liberar".formatted(reserva),
                "/interno/reservas/%s;x=1/consumir".formatted(reserva), "/interno/reservas/%%2e/%s/liberar".formatted(reserva),
                "/interno/articulos/%s/".formatted(reserva), "/interno//articulos/%s".formatted(reserva), "/interno/articulos/%%2e/%s".formatted(reserva),
                "/v1/interno/articulos/%s".formatted(reserva), "/v1/articulos/%s".formatted(reserva))) {
            for (String metodo : List.of("GET", "POST", "PUT", "DELETE", "PATCH")) {
                HttpResponse<String> r = enviar(metodo, ruta, null, "POST".equals(metodo) || "PUT".equals(metodo) ? "{}" : null);
                assertThat(r.statusCode()).as("%s %s sin credencial", metodo, ruta).isBetween(400, 499);
            }
        }
        String servicio = "Bearer %s".formatted(TokensDePrueba.servicio(PAR, "pedidos"));
        for (String metodo : List.of("PUT", "DELETE", "PATCH")) {
            for (String ruta : List.of("/interno/reservas", "/interno/reservas/%s/consumir".formatted(reserva), "/interno/articulos/%s".formatted(reserva))) {
                assertThat(enviar(metodo, ruta, servicio, "PUT".equals(metodo) ? "{}" : null).statusCode()).as("%s %s", metodo, ruta).isBetween(400, 499);
            }
        }
    }

    @Test
    void rv21_las_rutas_internas_no_aparecen_en_el_indice_ni_en_la_documentacion_publica() throws Exception {
        for (String ruta : List.of("/", "/v1", "/v3/api-docs", "/v2/api-docs", "/swagger-ui.html", "/swagger-ui/index.html", "/openapi.json",
                "/actuator", "/actuator/mappings", "/error", "/v1/catalogo/categorias", "/health")) {
            HttpResponse<String> r = enviar("GET", ruta, null, null);
            assertThat(r.body()).as("cuerpo de %s", ruta).doesNotContain("/interno").doesNotContain("reservas");
        }
    }

    @Test
    void rv21_sin_credencial_la_ruta_correcta_da_401_con_cuerpo_de_error_estable() throws Exception {
        HttpResponse<String> r = enviar("POST", "/interno/reservas", null, "{}");
        assertThat(r.statusCode()).isEqualTo(401);
        assertThat(r.headers().firstValue("content-type").orElse("")).startsWith("application/problem+json");
        assertThat(r.body()).contains("SESION_INVALIDA");
    }
}
