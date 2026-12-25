package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/** B19: con el proxy declarado de confianza, el cupo de la búsqueda es por visitante de Cloudflare y no por IP del túnel. */
@SpringBootTest
@AutoConfigureMockMvc
class BusquedaLimiteDeTasaConProxyApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        registro.add("rutaluvianos.jwt.jwks-url", () -> "http://127.0.0.1:1/jwks.json");
        registro.add("rutaluvianos.limite-de-tasa.busqueda-por-ip.maximo", () -> "3");
        registro.add("rutaluvianos.limite-de-tasa.busqueda-por-ip.ventana", () -> "PT1H");
        registro.add("rutaluvianos.limite-de-tasa.proxy-confiable", () -> "true");
    }

    @Autowired
    MockMvc mvc;

    private int estado(String ipDelTunel, String visitante) throws Exception {
        return mvc.perform(get("/v1/catalogo/productos").with(p -> {
            p.setRemoteAddr(ipDelTunel);
            return p;
        }).header("CF-Connecting-IP", visitante)).andReturn().getResponse().getStatus();
    }

    @Test
    void b19_cada_visitante_de_cloudflare_tiene_su_cupo_en_la_busqueda() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(estado("10.0.0.2", "198.51.100.7")).isEqualTo(200);
        }
        assertThat(estado("10.0.0.2", "198.51.100.7")).isEqualTo(429);
        assertThat(estado("10.0.0.2", "198.51.100.8")).as("otro visitante por el mismo túnel").isEqualTo(200);
    }
}
