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
 * N25: los rechazos repetidos del negocio no inflan la auditoría (un mismo rechazo se anota una vez por ventana y cada
 * usuario tiene un máximo) y el límite de tasa corta con 429 por usuario y por IP, también en la ficha pública.
 */
@SpringBootTest
@AutoConfigureMockMvc
class NegociosLimiteDeTasaApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final Par PAR = TokensDePrueba.nuevoPar();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.jwt.jwks-cache-ttl", () -> "PT1H");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.maximo", () -> "12");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.ventana", () -> "PT1H");
        registro.add("rutaluvianos.limite-de-tasa.por-usuario.maximo", () -> "6");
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

    private static String persona(UUID usuario) {
        return "Bearer %s".formatted(TokensDePrueba.acceso(PAR, usuario));
    }

    private void verificar429(MvcResult r) throws Exception {
        assertThat(r.getResponse().getStatus()).isEqualTo(429);
        assertThat(Long.parseLong(r.getResponse().getHeader("Retry-After"))).isGreaterThanOrEqualTo(1);
        JsonNode cuerpo = json.readTree(r.getResponse().getContentAsString());
        assertThat(cuerpo.get("codigo").asText()).isEqualTo("DEMASIADAS_PETICIONES");
        assertThat(cuerpo.get("detail").asText()).isEqualTo(DemasiadasPeticiones.MENSAJE);
    }

    @Test
    void n25_las_rutas_del_dueno_cuentan_por_usuario_la_peticion_7_es_429_sin_tocar_la_base() throws Exception {
        UUID dueña = UUID.randomUUID();
        for (int i = 0; i < 6; i++) {
            assertThat(mvc.perform(post("/v1/negocios").with(desde("203.0.113.%d".formatted(10 + i))).header("Authorization", persona(dueña))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"nombreComercial\":\"Limite %d\"}".formatted(i))).andReturn()
                    .getResponse().getStatus()).isEqualTo(201);
        }
        verificar429(mvc.perform(post("/v1/negocios").with(desde("203.0.113.99")).header("Authorization", persona(dueña))
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombreComercial\":\"Septima\"}")).andReturn());
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.negocio WHERE usuario_dueno_id = '%s'".formatted(dueña))).isEqualTo(6);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.negocio WHERE nombre_comercial = 'Septima'")).isZero();
    }

    @Test
    void n25_un_rechazo_repetido_de_un_mismo_usuario_deja_una_sola_fila_de_auditoria() throws Exception {
        UUID ajena = UUID.randomUUID();
        UUID negocio = UUID.randomUUID();
        for (int i = 0; i < 5; i++) {
            MvcResult r = mvc.perform(put("/v1/negocios/%s".formatted(negocio)).with(desde("203.0.113.%d".formatted(50 + i)))
                    .header("Authorization", persona(ajena)).contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn();
            assertThat(r.getResponse().getStatus()).isEqualTo(403);
        }
        assertThat(EscenarioDeApi.contar(BASE, """
                SELECT count(*) FROM catalogo.auditoria WHERE usuario_id = '%s' AND resultado = 'negado' AND accion = 'EDITAR_NEGOCIO'
                """.formatted(ajena))).isEqualTo(1);
    }

    @Test
    void n25_la_ficha_publica_cuenta_por_ip_y_otra_ip_no_se_ve_afectada() throws Exception {
        String ip = "198.51.100.77";
        for (int i = 0; i < 12; i++) {
            assertThat(mvc.perform(get("/v1/catalogo/negocios/%s".formatted(UUID.randomUUID())).with(desde(ip))).andReturn()
                    .getResponse().getStatus()).isEqualTo(404);
        }
        verificar429(mvc.perform(get("/v1/catalogo/negocios/%s".formatted(UUID.randomUUID())).with(desde(ip))).andReturn());
        assertThat(mvc.perform(get("/v1/catalogo/negocios/%s".formatted(UUID.randomUUID())).with(desde("198.51.100.78"))).andReturn()
                .getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void n25_los_rechazos_distintos_de_un_admin_se_cortan_por_usuario_y_no_inflan_la_auditoria() throws Exception {
        UUID admin = UUID.randomUUID();
        String token = "Bearer %s".formatted(TokensDePrueba.firmar(PAR, c -> c.claim("amr", List.of("pwd", "mfa", "app")), admin, "admin"));
        int respondidos = 0;
        for (int i = 0; i < 40; i++) {
            MvcResult r = mvc.perform(post("/v1/admin/negocios/%s/aprobar".formatted(UUID.randomUUID()))
                    .with(desde("192.0.2.%d".formatted(i + 1))).header("Authorization", token)).andReturn();
            if (r.getResponse().getStatus() == 404) {
                respondidos++;
            } else {
                verificar429(r);
            }
        }
        assertThat(respondidos).as("el tope por usuario corta antes de 40").isEqualTo(6);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE usuario_id = '%s' AND resultado = 'negado'"
                .formatted(admin))).isLessThanOrEqualTo(6);
    }
}
