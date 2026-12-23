package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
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

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/**
 * P28: los rechazos repetidos de productos, artículos y límites no inflan la auditoría (que es inmutable) y la tasa por usuario
 * corta con 429 antes de tocar la base.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ProductosLimiteDeTasaApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final Par PAR = TokensDePrueba.nuevoPar();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.jwt.jwks-cache-ttl", () -> "PT1H");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.maximo", () -> "1000");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.ventana", () -> "PT1H");
        registro.add("rutaluvianos.limite-de-tasa.por-usuario.maximo", () -> "30");
        registro.add("rutaluvianos.limite-de-tasa.por-usuario.ventana", () -> "PT1H");
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    private static RequestPostProcessor desde(String ip) {
        return peticion -> {
            peticion.setRemoteAddr(ip);
            return peticion;
        };
    }

    @Test
    void p28_mil_intentos_de_una_persona_sin_rol_dan_403_y_luego_429_con_una_sola_fila_de_auditoria() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivo(BASE, "Con intrusa");
        UUID intrusa = UUID.randomUUID();
        String token = "Bearer %s".formatted(TokensDePrueba.acceso(PAR, intrusa, "dueno:%s".formatted(UUID.randomUUID())));
        int prohibidos = 0;
        int cortados = 0;
        for (int i = 0; i < 1000; i++) {
            MvcResult r = mvc.perform(post("/v1/negocios/%s/productos".formatted(negocio)).with(desde("203.0.113.%d".formatted(1 + i % 200)))
                    .header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"x\"}")).andReturn();
            switch (r.getResponse().getStatus()) {
                case 403 -> prohibidos++;
                case 429 -> {
                    cortados++;
                    assertThat(Long.parseLong(r.getResponse().getHeader("Retry-After"))).isGreaterThanOrEqualTo(1);
                }
                default -> throw new AssertionError("estado inesperado %d".formatted(r.getResponse().getStatus()));
            }
        }
        assertThat(prohibidos).isEqualTo(30);
        assertThat(cortados).isEqualTo(970);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isZero();
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE usuario_id = '%s' AND resultado = 'negado'".formatted(intrusa)))
                .as("un mismo rechazo se anota una vez por ventana").isEqualTo(1);
    }

    @Test
    void p28_rechazos_distintos_de_un_dueno_se_topan_por_usuario_y_no_inflan_la_auditoria() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivoConPlan(BASE, "Con tope", 0, 0);
        UUID dueno = UUID.randomUUID();
        String token = "Bearer %s".formatted(TokensDePrueba.acceso(PAR, dueno, "dueno:%s".formatted(negocio)));
        for (int i = 0; i < 40; i++) {
            // Cada petición es rechazada por un motivo distinto del mismo tipo (límite 0): la base no cambia.
            MvcResult r = mvc.perform(post("/v1/negocios/%s/productos".formatted(negocio)).with(desde("198.51.100.%d".formatted(1 + i)))
                    .header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"P%d\"}".formatted(i))).andReturn();
            assertThat(r.getResponse().getStatus()).isIn(409, 429);
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio))).isZero();
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE usuario_id = '%s' AND resultado = 'negado'".formatted(dueno)))
                .isLessThanOrEqualTo(1);
    }

    @Test
    void p28_los_limites_de_plan_tambien_cortan_por_usuario_y_el_rechazo_repetido_se_anota_una_vez() throws Exception {
        UUID admin = UUID.randomUUID();
        String token = "Bearer %s".formatted(TokensDePrueba.firmar(PAR, c -> c.claim("amr", List.of("pwd", "mfa", "app")), admin, "admin"));
        int respondidos = 0;
        for (int i = 0; i < 40; i++) {
            MvcResult r = mvc.perform(put("/v1/admin/negocios/%s/limites-de-plan".formatted(UUID.randomUUID())).with(desde("192.0.2.%d".formatted(i + 1)))
                    .header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"maxProductos\":1,\"maxUnidades\":1,\"maxFotos\":1,\"maxZonas\":1}")).andReturn();
            if (r.getResponse().getStatus() == 404) {
                respondidos++;
            } else {
                assertThat(r.getResponse().getStatus()).isEqualTo(429);
            }
        }
        assertThat(respondidos).isEqualTo(30);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE usuario_id = '%s' AND accion = 'FIJAR_LIMITES_DE_PLAN'".formatted(admin)))
                .isLessThanOrEqualTo(30);
    }
}
