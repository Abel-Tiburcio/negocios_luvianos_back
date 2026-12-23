package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;

/** H-11 (e): el tope del cuerpo es explícito; si el Content-Length ya lo pasa, ni se llega a la cadena. */
class FiltroDeTamanoDeCuerpoTest {

    private final FiltroDeTamanoDeCuerpo filtro = new FiltroDeTamanoDeCuerpo(100, new ObjectMapper());

    @Test
    void un_content_length_mayor_al_tope_se_corta_con_413_sin_llamar_a_la_cadena() throws Exception {
        MockHttpServletRequest peticion = new MockHttpServletRequest("POST", "/v1/x");
        peticion.setContent(new byte[101]);
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        AtomicBoolean llamada = new AtomicBoolean();
        filtro.doFilter(peticion, respuesta, (rq, rs) -> llamada.set(true));
        assertThat(respuesta.getStatus()).isEqualTo(413);
        assertThat(respuesta.getContentAsString()).contains("CUERPO_DEMASIADO_GRANDE");
        assertThat(llamada).isFalse();
    }

    @Test
    void un_cuerpo_justo_en_el_tope_pasa() throws Exception {
        MockHttpServletRequest peticion = new MockHttpServletRequest("POST", "/v1/x");
        peticion.setContent(new byte[100]);
        AtomicBoolean llamada = new AtomicBoolean();
        filtro.doFilter(peticion, new MockHttpServletResponse(), (rq, rs) -> {
            llamada.set(true);
            assertThat(rq.getInputStream().readAllBytes()).hasSize(100);
        });
        assertThat(llamada).isTrue();
    }

    @Test
    void el_tope_debe_ser_positivo() {
        assertThatThrownBy(() -> new FiltroDeTamanoDeCuerpo(0, new ObjectMapper())).isInstanceOf(IllegalArgumentException.class);
    }
}
