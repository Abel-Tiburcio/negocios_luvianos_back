package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/**
 * El tope de los listados ({@code rutaluvianos.listado.maximo}) en «mis negocios» y en la lista del admin: con más filas
 * que el tope, la respuesta trae solo el tope y las más nuevas primero. Esta clase fija el tope en 3.
 */
@SpringBootTest
@AutoConfigureMockMvc
class NegociosListadoApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final Par PAR = TokensDePrueba.nuevoPar();
    private static final int TOPE = 3;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.listado.maximo", () -> Integer.toString(TOPE));
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private JsonNode crear(UUID dueña, String nombre) throws Exception {
        MvcResult r = mvc.perform(post("/v1/negocios").header("Authorization", "Bearer %s".formatted(TokensDePrueba.acceso(PAR, dueña)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombreComercial\":\"%s\"}".formatted(nombre))).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        return json.readTree(r.getResponse().getContentAsString());
    }

    @Test
    void con_mas_negocios_que_el_tope_la_duena_recibe_solo_el_tope_y_los_mas_nuevos() throws Exception {
        UUID dueña = UUID.randomUUID();
        for (int i = 0; i < TOPE + 2; i++) {
            crear(dueña, "Negocio %d".formatted(i));
        }
        JsonNode lista = json.readTree(mvc.perform(get("/v1/negocios")
                .header("Authorization", "Bearer %s".formatted(TokensDePrueba.acceso(PAR, dueña)))).andReturn().getResponse().getContentAsString());
        assertThat(lista.get("negocios")).hasSize(TOPE);
        assertThat(lista.get("negocios").path(0).get("nombreComercial").asText()).isEqualTo("Negocio %d".formatted(TOPE + 1));
    }

    @Test
    void con_mas_negocios_que_el_tope_el_admin_recibe_solo_el_tope() throws Exception {
        UUID dueña = UUID.randomUUID();
        for (int i = 0; i < TOPE + 2; i++) {
            crear(dueña, "Para el admin %d".formatted(i));
        }
        String admin = "Bearer %s".formatted(TokensDePrueba.firmar(PAR, c -> c.claim("amr", List.of("pwd", "mfa", "app")), UUID.randomUUID(), "admin"));
        for (String ruta : List.of("/v1/admin/negocios", "/v1/admin/negocios?estado=BORRADOR")) {
            JsonNode lista = json.readTree(mvc.perform(get(ruta).header("Authorization", admin)).andReturn().getResponse().getContentAsString());
            assertThat(lista.get("negocios")).as(ruta).hasSize(TOPE);
        }
    }
}
