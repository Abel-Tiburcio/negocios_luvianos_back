package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/** H-09: con {@code CATALOGO_PROXY_CONFIABLE=true} el tope por IP cuenta la IP de Cloudflare y no la del túnel. */
@SpringBootTest
@AutoConfigureMockMvc
class LimiteDeTasaConProxyApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(TokensDePrueba.nuevoPar());
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.limite-de-tasa.por-ip.maximo", () -> "3");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.ventana", () -> "PT1H");
        registro.add("rutaluvianos.limite-de-tasa.proxy-confiable", () -> "true");
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    private int estado(String ipDelTunel, String ipDeCloudflare) throws Exception {
        return mvc.perform(get("/v1/negocios/%s/productos".formatted(UUID.randomUUID()))
                .with(p -> {
                    p.setRemoteAddr(ipDelTunel);
                    return p;
                })
                .header("CF-Connecting-IP", ipDeCloudflare)
                .header("Authorization", "Bearer basura")).andReturn().getResponse().getStatus();
    }

    @Test
    void cada_visitante_de_cloudflare_tiene_su_propio_cupo_y_el_tunel_no_los_junta() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(estado("10.0.0.2", "198.51.100.7")).isEqualTo(401);
        }
        assertThat(estado("10.0.0.2", "198.51.100.7")).as("el mismo visitante se pasa del tope").isEqualTo(429);
        assertThat(estado("10.0.0.2", "198.51.100.8")).as("otro visitante por el mismo tunel entra").isEqualTo(401);
    }
}
