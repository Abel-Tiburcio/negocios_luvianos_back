package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.domain.error.DemasiadasPeticiones;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/**
 * H-01: nadie puede inflar la auditoría ni la base a golpes. Topes chicos (10 por IP, 5 por usuario en la ventana) para
 * probarlos de punta a punta. Cada prueba usa IP y usuarios propios porque el límite recuerda entre pruebas.
 */
@SpringBootTest
@AutoConfigureMockMvc
class LimiteDeTasaApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final Par PAR = TokensDePrueba.nuevoPar();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.jwt.jwks-cache-ttl", () -> "PT1H");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.maximo", () -> "10");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.ventana", () -> "PT1H");
        registro.add("rutaluvianos.limite-de-tasa.por-usuario.maximo", () -> "5");
        registro.add("rutaluvianos.limite-de-tasa.por-usuario.ventana", () -> "PT1H");
    }

    private static UUID negocio;

    @BeforeAll
    static void negocio() {
        negocio = EscenarioDeApi.crearNegocioActivo(BASE, "Abarrotes Doña Mary");
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private static RequestPostProcessor desde(String ip) {
        return peticion -> {
            peticion.setRemoteAddr(ip);
            return peticion;
        };
    }

    private MvcResult crearDesde(String ip, String bearer, UUID enNegocio, String nombre) throws Exception {
        return mvc.perform(post("/v1/negocios/%s/productos".formatted(enNegocio)).with(desde(ip))
                .header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"%s\"}".formatted(nombre))).andReturn();
    }

    private MvcResult listarDesde(String ip, String bearer) throws Exception {
        return mvc.perform(get("/v1/negocios/%s/productos".formatted(negocio)).with(desde(ip))
                .header("Authorization", bearer)).andReturn();
    }

    private static String bearerDe(UUID usuario, String... roles) {
        return "Bearer %s".formatted(TokensDePrueba.acceso(PAR, usuario, roles));
    }

    private void verificar429(MvcResult r) throws Exception {
        assertThat(r.getResponse().getStatus()).isEqualTo(429);
        assertThat(Long.parseLong(r.getResponse().getHeader("Retry-After"))).isGreaterThanOrEqualTo(1);
        assertThat(r.getResponse().getContentType()).startsWith("application/problem+json");
        JsonNode cuerpo = json.readTree(r.getResponse().getContentAsString());
        assertThat(cuerpo.get("codigo").asText()).isEqualTo("DEMASIADAS_PETICIONES");
        assertThat(cuerpo.get("detail").asText()).isEqualTo(DemasiadasPeticiones.MENSAJE);
        assertThat(cuerpo.get("traza").asText()).matches("[0-9a-f]{8}");
        assertThat(r.getResponse().getContentAsString()).doesNotContain("PT1H").doesNotContain("por-ip").doesNotContain("usuario:");
    }

    @Test
    void por_ip_la_peticion_numero_11_es_429_con_retry_after_y_cuerpo_generico() throws Exception {
        String ip = "198.51.100.1";
        for (int i = 0; i < 10; i++) {
            // Cada una con un usuario nuevo para que solo el tope por IP pueda cortar.
            assertThat(listarDesde(ip, bearerDe(UUID.randomUUID(), "empleado:%s".formatted(negocio))).getResponse().getStatus())
                    .isEqualTo(200);
        }
        verificar429(listarDesde(ip, bearerDe(UUID.randomUUID(), "empleado:%s".formatted(negocio))));
    }

    @Test
    void el_tope_por_ip_corta_antes_de_validar_el_token_y_cuenta_tambien_a_los_anonimos() throws Exception {
        String ip = "198.51.100.2";
        for (int i = 0; i < 10; i++) {
            assertThat(listarDesde(ip, "Bearer basura").getResponse().getStatus()).isEqualTo(401);
        }
        MvcResult r = listarDesde(ip, "Bearer basura");
        verificar429(r);
        MvcResult sinToken = mvc.perform(get("/v1/negocios/%s/productos".formatted(negocio)).with(desde(ip))).andReturn();
        assertThat(sinToken.getResponse().getStatus()).as("sin token tambien: 429, no 401").isEqualTo(429);
    }

    @Test
    void otra_ip_no_se_ve_afectada_y_la_salud_nunca_se_limita() throws Exception {
        String agotada = "198.51.100.3";
        for (int i = 0; i < 12; i++) {
            listarDesde(agotada, "Bearer basura");
        }
        assertThat(listarDesde("198.51.100.4", bearerDe(UUID.randomUUID(), "empleado:%s".formatted(negocio)))
                .getResponse().getStatus()).isEqualTo(200);
        for (int i = 0; i < 30; i++) {
            assertThat(mvc.perform(get("/actuator/health").with(desde(agotada))).andReturn().getResponse().getStatus())
                    .isEqualTo(200);
        }
    }

    @Test
    void cabeceras_falsas_no_cambian_la_ip_con_la_bandera_apagada() throws Exception {
        String ip = "198.51.100.5";
        for (int i = 0; i < 10; i++) {
            mvc.perform(get("/v1/negocios/%s/productos".formatted(negocio)).with(desde(ip))
                    .header("X-Forwarded-For", "10.9.9.%d".formatted(i)).header("CF-Connecting-IP", "10.8.8.%d".formatted(i))
                    .header("X-Real-IP", "10.7.7.%d".formatted(i)).header("Authorization", "Bearer basura")).andReturn();
        }
        MvcResult r = mvc.perform(get("/v1/negocios/%s/productos".formatted(negocio)).with(desde(ip))
                .header("X-Forwarded-For", "10.9.9.99").header("CF-Connecting-IP", "10.8.8.99")
                .header("Authorization", "Bearer basura")).andReturn();
        verificar429(r);
    }

    @Test
    void por_usuario_la_sexta_peticion_es_429_aunque_cambie_de_ip_y_no_afecta_a_otro_usuario() throws Exception {
        UUID usuario = UUID.randomUUID();
        String bearer = bearerDe(usuario, "dueno:%s".formatted(negocio));
        for (int i = 0; i < 5; i++) {
            assertThat(listarDesde("203.0.113.%d".formatted(10 + i), bearer).getResponse().getStatus()).isEqualTo(200);
        }
        verificar429(listarDesde("203.0.113.99", bearer));
        assertThat(listarDesde("203.0.113.98", bearerDe(UUID.randomUUID(), "dueno:%s".formatted(negocio)))
                .getResponse().getStatus()).as("otro usuario sigue entrando").isEqualTo(200);
    }

    @Test
    void un_429_no_ejecuta_la_operacion_ni_deja_auditoria() throws Exception {
        UUID usuario = UUID.randomUUID();
        String bearer = bearerDe(usuario, "dueno:%s".formatted(negocio));
        long productosAntes = EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto");
        for (int i = 0; i < 5; i++) {
            assertThat(crearDesde("203.0.113.%d".formatted(20 + i), bearer, negocio, "Hecho %d".formatted(i))
                    .getResponse().getStatus()).isEqualTo(201);
        }
        long auditoriaAntes = EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria");
        for (int i = 0; i < 20; i++) {
            verificar429(crearDesde("203.0.113.%d".formatted(40 + i), bearer, negocio, "Rebasado %d".formatted(i)));
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto")).isEqualTo(productosAntes + 5);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria"))
                .as("los 429 no dejan fila").isEqualTo(auditoriaAntes);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE nombre LIKE 'Rebasado%'")).isZero();
    }

    @Test
    void inundar_con_posts_a_negocios_ajenos_no_infla_la_auditoria_mas_alla_del_tope_por_usuario() throws Exception {
        UUID atacante = UUID.randomUUID();
        String bearer = bearerDe(atacante, "dueno:%s".formatted(negocio));
        int respuestas429 = 0;
        for (int i = 0; i < 300; i++) {
            MvcResult r = crearDesde("192.0.2.%d".formatted(i % 250 + 1), bearer, UUID.randomUUID(), "x");
            if (r.getResponse().getStatus() == 429) {
                respuestas429++;
            }
        }
        long filas = EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE usuario_id = '%s'".formatted(atacante));
        assertThat(respuestas429).isGreaterThanOrEqualTo(290);
        assertThat(filas).as("a lo mucho los 5 que pasaron el tope por usuario").isLessThanOrEqualTo(5);
    }
}
