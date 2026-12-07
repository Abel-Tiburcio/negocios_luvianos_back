package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Traza por petición y CORS restringido (docs/59 §2 y §4, entrega 6a T7).
 *
 * <p>La traza debe ser corta, distinta en cada petición y la misma en cabecera y cuerpo. CORS
 * solo deja pasar los orígenes configurados: nunca {@code *}.</p>
 *
 * <p><strong>Sin seguridad a propósito:</strong> esta rebanada no carga la cadena de
 * {@code ConfiguracionDeSeguridad} (con Security en el classpath, {@code @WebMvcTest} pondría su
 * cadena por defecto y todo daría 401). Lo que aquí se prueba es la traza y el CORS de MVC; el
 * 401/403 con cuerpo RFC 7807 lo prueba {@code JwtApiTest} contra el contexto completo
 * (docs/70 §4).</p>
 */
@WebMvcTest(controllers = ControladorDePrueba.class,
        excludeAutoConfiguration = SecurityAutoConfiguration.class)
@AutoConfigureMockMvc
class TrazaYCorsTest {

    private static final String ORIGEN_PERMITIDO = "http://localhost:4200";
    private static final String ORIGEN_PROHIBIDO = "http://malicioso.example";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Test
    @DisplayName("cada petición lleva un X-Traza de 8 hex y dos peticiones no lo comparten")
    void laTrazaEsCortaYDistintaPorPeticion() throws Exception {
        String primera = mvc.perform(get("/prueba/ok"))
                .andExpect(status().isOk())
                .andExpect(header().string(FiltroDeTraza.CABECERA,
                        org.hamcrest.Matchers.matchesPattern("[0-9a-f]{8}")))
                .andReturn().getResponse().getHeader(FiltroDeTraza.CABECERA);

        String segunda = mvc.perform(get("/prueba/ok"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader(FiltroDeTraza.CABECERA);

        assertNotEquals(primera, segunda, "cada petición debe tener su propia traza");
    }

    @Test
    @DisplayName("la traza del cuerpo RFC 7807 coincide con la cabecera de esa petición")
    void laTrazaDelCuerpoCoincideConLaCabecera() throws Exception {
        MvcResult resultado = mvc.perform(get("/prueba/correo"))
                .andExpect(status().isBadRequest())
                .andReturn();

        String cabecera = resultado.getResponse().getHeader(FiltroDeTraza.CABECERA);
        String cuerpo = json.readTree(resultado.getResponse().getContentAsByteArray())
                .get("traza").asText();

        assertEquals(cabecera, cuerpo,
                "soporte debe poder cruzar la cabecera con el cuerpo del error");
    }

    @Test
    @DisplayName("las cabeceras de seguridad vienen en respuestas correctas y de error")
    void lasCabecerasDeSeguridadSiempreVienen() throws Exception {
        for (String ruta : new String[] {"/prueba/ok", "/prueba/correo"}) {
            mvc.perform(get(ruta))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Referrer-Policy",
                            "strict-origin-when-cross-origin"));
        }
    }

    @Test
    @DisplayName("un origen permitido recibe Access-Control-Allow-Origin")
    void elOrigenPermitidoPasa() throws Exception {
        mvc.perform(get("/prueba/ok").header(HttpHeaders.ORIGIN, ORIGEN_PERMITIDO))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        ORIGEN_PERMITIDO));
    }

    @Test
    @DisplayName("los dos orígenes de desarrollo están permitidos por defecto")
    void losDosOrigenesDeDesarrolloPasan() throws Exception {
        for (String origen : new String[] {ORIGEN_PERMITIDO, "http://localhost:3000"}) {
            mvc.perform(get("/prueba/ok").header(HttpHeaders.ORIGIN, origen))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origen));
        }
    }

    @Test
    @DisplayName("un origen no permitido NO recibe Access-Control-Allow-Origin")
    void elOrigenProhibidoNoRecibeCabecera() throws Exception {
        mvc.perform(get("/prueba/ok").header(HttpHeaders.ORIGIN, ORIGEN_PROHIBIDO))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    @DisplayName("el preflight de un origen permitido responde con CORS")
    void elPreflightPermitidoPasa() throws Exception {
        mvc.perform(options("/prueba/ok")
                        .header(HttpHeaders.ORIGIN, ORIGEN_PERMITIDO)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        ORIGEN_PERMITIDO))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS,
                        org.hamcrest.Matchers.containsString("GET")));
    }

    @Test
    @DisplayName("el preflight de un origen prohibido no recibe CORS")
    void elPreflightProhibidoNoRecibeCabecera() throws Exception {
        mvc.perform(options("/prueba/ok")
                        .header(HttpHeaders.ORIGIN, ORIGEN_PROHIBIDO)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}
