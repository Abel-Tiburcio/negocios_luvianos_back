package mx.rutaluvianos.catalogo.adapter.in.rest.reservas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * Lo que la cadena interna no lista se niega ({@code anyRequest().denyAll()}): se registra un controlador de prueba bajo
 * {@code /interno/} que NO está en ninguna regla y se comprueba que ni un servicio autorizado para las reservas lo alcanza. Si la
 * cadena pasara a «autenticado» o «público», esta prueba falla.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(InternoDeniegaLoNoListadoApiTest.ControladorNoListado.class)
class InternoDeniegaLoNoListadoApiTest {

    @RestController
    static class ControladorNoListado {
        @GetMapping("/interno/no-listada")
        String ruta() {
            return "alcanzada";
        }
    }

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    @Test
    void una_ruta_interna_que_ninguna_regla_lista_da_401_sin_token_y_403_con_un_servicio_autorizado() throws Exception {
        assertThat(mvc.perform(get("/interno/no-listada")).andReturn().getResponse().getStatus()).as("sin token").isEqualTo(401);
        String pedidos = "Bearer %s".formatted(TokensDePrueba.servicio(PAR, "pedidos"));
        var respuesta = mvc.perform(get("/interno/no-listada").header("Authorization", pedidos)).andReturn().getResponse();
        assertThat(respuesta.getStatus()).as("servicio válido y autorizado para reservas, pero la ruta no está listada").isEqualTo(403);
        assertThat(respuesta.getContentAsString()).doesNotContain("alcanzada");
    }
}
