package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** El filtro por sí solo (sin Spring Security, que repite algunas cabeceras): siempre pone nosniff y la política de referente. */
class FiltroDeCabecerasTest {

    @Test
    void pone_nosniff_y_referrer_policy_en_toda_respuesta() throws Exception {
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        new FiltroDeCabeceras().doFilter(new MockHttpServletRequest("GET", "/cualquiera"), respuesta, new MockFilterChain());
        assertThat(respuesta.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(respuesta.getHeader("Referrer-Policy")).isEqualTo("strict-origin-when-cross-origin");
    }
}
