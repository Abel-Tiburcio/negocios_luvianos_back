package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * B19 (docs/93): la búsqueda pública se corta a las 60 por minuto por IP con 429 y Retry-After. Aquí el tope es el de fábrica
 * (60 y un minuto): ninguna propiedad lo cambia, para que la prueba falle si alguien baja o sube el valor por defecto.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BusquedaLimiteDeTasaApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        registro.add("rutaluvianos.jwt.jwks-url", () -> "http://127.0.0.1:1/jwks.json");
    }

    @Autowired
    MockMvc mvc;

    private MvcResult pedir(String ip, String... cabeceras) throws Exception {
        var peticion = get("/v1/catalogo/productos?q=pan").with(p -> {
            p.setRemoteAddr(ip);
            return p;
        });
        for (int i = 0; i < cabeceras.length; i += 2) {
            peticion = peticion.header(cabeceras[i], cabeceras[i + 1]);
        }
        return mvc.perform(peticion).andReturn();
    }

    @Test
    void b19_la_peticion_61_de_la_misma_ip_da_429_con_retry_after_y_las_60_primeras_dan_200() throws Exception {
        for (int i = 1; i <= 60; i++) {
            assertThat(pedir("203.0.113.10").getResponse().getStatus()).as("petición %d", i).isEqualTo(200);
        }
        MvcResult corte = pedir("203.0.113.10");
        assertThat(corte.getResponse().getStatus()).isEqualTo(429);
        assertThat(Long.parseLong(corte.getResponse().getHeader("Retry-After"))).isBetween(1L, 60L);
        String cuerpo = corte.getResponse().getContentAsString();
        assertThat(cuerpo).contains("DEMASIADAS_PETICIONES").doesNotContain("203.0.113.10").doesNotContain("pan");
        assertThat(pedir("203.0.113.10").getResponse().getStatus()).as("sigue cortada").isEqualTo(429);
    }

    @Test
    void b19_otra_ip_no_se_ve_afectada_y_las_cabeceras_de_reenvio_no_saltan_el_limite() throws Exception {
        for (int i = 0; i < 61; i++) {
            pedir("203.0.113.20");
        }
        assertThat(pedir("203.0.113.20").getResponse().getStatus()).isEqualTo(429);
        assertThat(pedir("203.0.113.21").getResponse().getStatus()).as("otra IP, otro cupo").isEqualTo(200);
        // Sin proxy de confianza, X-Forwarded-For y CF-Connecting-IP son texto del cliente: no cambian de cupo.
        assertThat(pedir("203.0.113.20", "X-Forwarded-For", "198.51.100.1").getResponse().getStatus()).isEqualTo(429);
        assertThat(pedir("203.0.113.20", "CF-Connecting-IP", "198.51.100.2").getResponse().getStatus()).isEqualTo(429);
        assertThat(pedir("203.0.113.20", "X-Real-IP", "198.51.100.3").getResponse().getStatus()).isEqualTo(429);
    }

    @Test
    void b19_el_cupo_de_la_busqueda_es_aparte_del_de_las_demas_rutas() throws Exception {
        for (int i = 0; i < 61; i++) {
            pedir("203.0.113.30");
        }
        assertThat(pedir("203.0.113.30").getResponse().getStatus()).isEqualTo(429);
        int otraRuta = mvc.perform(get("/v1/catalogo/categorias").with(p -> {
            p.setRemoteAddr("203.0.113.30");
            return p;
        })).andReturn().getResponse().getStatus();
        assertThat(otraRuta).as("agotar la búsqueda no corta las demás rutas").isNotEqualTo(429);
    }

    @Test
    void h4_la_ficha_publica_con_token_invalido_sigue_dando_401_y_no_gasta_el_cupo_de_la_busqueda() throws Exception {
        for (int i = 0; i < 70; i++) {
            int estado = mvc.perform(get("/v1/catalogo/productos/%s".formatted(UUID.randomUUID())).with(p -> {
                p.setRemoteAddr("203.0.113.40");
                return p;
            }).header("Authorization", "Bearer basura")).andReturn().getResponse().getStatus();
            assertThat(estado).as("ficha %d", i).isEqualTo(401);
        }
        assertThat(pedir("203.0.113.40").getResponse().getStatus()).as("la ficha no consumió el cupo de la búsqueda").isEqualTo(200);
    }

    @Test
    void x02_las_peticiones_head_de_la_busqueda_tambien_cuentan_para_el_limite() throws Exception {
        for (int i = 0; i < 30; i++) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head("/v1/catalogo/productos?q=pan").with(p -> {
                p.setRemoteAddr("203.0.113.50");
                return p;
            }));
        }
        for (int i = 0; i < 30; i++) {
            assertThat(pedir("203.0.113.50").getResponse().getStatus()).as("get %d", i).isEqualTo(200);
        }
        assertThat(pedir("203.0.113.50").getResponse().getStatus()).as("30 HEAD + 30 GET = 60: la siguiente se corta").isEqualTo(429);
    }
}
