package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.List;
import java.util.UUID;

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
 * Las rutas de categorías respetan los límites de tasa que ya existen (por IP y por usuario) y la auditoría de rechazos
 * no se infla: la ruta pública cuenta por IP, las de administración por IP y por usuario, y un rechazo repetido
 * (intentar abrir una prohibida) deja una sola fila por ventana.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CategoriasLimiteDeTasaApiTest {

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

    private static String admin(UUID usuario) {
        return "Bearer %s".formatted(TokensDePrueba.firmar(PAR, c -> c.claim("amr", List.of("pwd", "mfa", "app")), usuario, "admin"));
    }

    private void verificar429(MvcResult r) throws Exception {
        assertThat(r.getResponse().getStatus()).isEqualTo(429);
        assertThat(Long.parseLong(r.getResponse().getHeader("Retry-After"))).isGreaterThanOrEqualTo(1);
        JsonNode cuerpo = json.readTree(r.getResponse().getContentAsString());
        assertThat(cuerpo.get("codigo").asText()).isEqualTo("DEMASIADAS_PETICIONES");
        assertThat(cuerpo.get("detail").asText()).isEqualTo(DemasiadasPeticiones.MENSAJE);
    }

    @Test
    void la_ruta_publica_cuenta_por_ip_la_peticion_11_es_429_sin_sesion() throws Exception {
        String ip = "198.51.100.11";
        for (int i = 0; i < 10; i++) {
            assertThat(mvc.perform(get("/v1/catalogo/categorias").with(desde(ip))).andReturn().getResponse().getStatus()).isEqualTo(200);
        }
        verificar429(mvc.perform(get("/v1/catalogo/categorias").with(desde(ip))).andReturn());
        // Otra IP no se ve afectada.
        assertThat(mvc.perform(get("/v1/catalogo/categorias").with(desde("198.51.100.12"))).andReturn().getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void las_rutas_de_administracion_cuentan_por_usuario_la_peticion_6_es_429_sin_tocar_la_base() throws Exception {
        UUID adminId = UUID.randomUUID();
        String token = admin(adminId);
        long antes = EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.categoria");
        for (int i = 0; i < 5; i++) {
            String nombre = "Limite %s %d".formatted(adminId.toString().substring(0, 6), i);
            // IP distinta en cada una para que solo el tope por usuario pueda cortar.
            assertThat(mvc.perform(post("/v1/admin/categorias").with(desde("203.0.113.%d".formatted(10 + i)))
                    .header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"nombre\":\"%s\"}".formatted(nombre))).andReturn().getResponse().getStatus()).isEqualTo(201);
        }
        verificar429(mvc.perform(post("/v1/admin/categorias").with(desde("203.0.113.99")).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Sexta\"}")).andReturn());
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.categoria")).isEqualTo(antes + 5);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.categoria WHERE nombre = 'Sexta'")).isZero();
    }

    @Test
    void un_rechazo_repetido_de_abrir_una_prohibida_deja_una_sola_fila_de_auditoria() throws Exception {
        UUID adminId = UUID.randomUUID();
        String token = admin(adminId);
        String id = EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Animales vivos'").getFirst();
        for (int i = 0; i < 5; i++) {
            assertThat(mvc.perform(put("/v1/admin/categorias/%s".formatted(id)).with(desde("203.0.113.%d".formatted(50 + i)))
                    .header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"estadoApertura\":\"ABIERTA\",\"version\":0}")).andReturn().getResponse().getStatus()).isEqualTo(409);
        }
        assertThat(EscenarioDeApi.contar(BASE, """
                SELECT count(*) FROM catalogo.auditoria WHERE usuario_id = '%s' AND resultado = 'negado'
                  AND accion = 'CAMBIAR_CATEGORIA'
                """.formatted(adminId))).isEqualTo(1);
    }
}
