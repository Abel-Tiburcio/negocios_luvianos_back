package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.Set;
import java.util.TreeSet;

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
 * Revisión H8: el 429 de la búsqueda lleva las mismas cabeceras que el 429 general del servicio (los dos se escriben antes de la
 * cadena de seguridad, igual que en las demás rutas). Hoy ninguno de los dos trae {@code Cache-Control} ni
 * {@code X-Frame-Options}, que sí llevan los 200: se deja así por consistencia y queda anotado como duda en el README.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BusquedaCabecerasDel429ApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        registro.add("rutaluvianos.jwt.jwks-url", () -> "http://127.0.0.1:1/jwks.json");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.maximo", () -> "100");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.ventana", () -> "PT1H");
        registro.add("rutaluvianos.limite-de-tasa.busqueda-por-ip.maximo", () -> "2");
        registro.add("rutaluvianos.limite-de-tasa.busqueda-por-ip.ventana", () -> "PT1H");
    }

    @Autowired
    MockMvc mvc;

    private MvcResult pedir(String ruta, String ip) throws Exception {
        return mvc.perform(get(ruta).with(p -> {
            p.setRemoteAddr(ip);
            return p;
        })).andReturn();
    }

    @Test
    void h8_el_429_de_la_busqueda_y_el_429_general_llevan_las_mismas_cabeceras() throws Exception {
        MvcResult general = null;
        for (int i = 0; i < 101; i++) {
            general = pedir("/v1/catalogo/categorias", "203.0.113.70");
        }
        assertThat(general.getResponse().getStatus()).isEqualTo(429);
        MvcResult busqueda = null;
        for (int i = 0; i < 3; i++) {
            busqueda = pedir("/v1/catalogo/productos", "203.0.113.71");
        }
        assertThat(busqueda.getResponse().getStatus()).isEqualTo(429);
        Set<String> delGeneral = new TreeSet<>(general.getResponse().getHeaderNames());
        Set<String> delaBusqueda = new TreeSet<>(busqueda.getResponse().getHeaderNames());
        assertThat(delaBusqueda).isEqualTo(delGeneral);
        assertThat(delaBusqueda).contains("Retry-After", "X-Traza", "X-Content-Type-Options");
        assertThat(delaBusqueda).as("hoy ningún 429 del servicio las lleva (se anota en el README)").doesNotContain("Cache-Control", "X-Frame-Options");
        assertThat(pedir("/v1/catalogo/productos", "203.0.113.72").getResponse().getHeaderNames()).contains("Cache-Control", "X-Frame-Options");
    }
}
