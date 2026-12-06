package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/**
 * Contrato de los errores del propio framework web (docs/59 §2, decisión 163).
 *
 * <p>Antes, {@code @ExceptionHandler(Exception.class)} se tragaba el 404, el 405, el 406 y el
 * JSON mal formado y los convertía en 500 con alerta. Estas pruebas fijan el HTTP correcto, el
 * cuerpo RFC 7807 con traza, la cabecera {@code Allow} del 405 y que un 404 no se registre como
 * ERROR.</p>
 */
@WebMvcTest(controllers = ControladorDePrueba.class)
@AutoConfigureMockMvc
class ErroresDelFrameworkTest {

    @Autowired
    private MockMvc mvc;

    private final Logger registroDelManejador =
            (Logger) LoggerFactory.getLogger(ManejadorDeErrores.class);
    private ListAppender<ILoggingEvent> eventos;

    @BeforeEach
    void escucharElRegistro() {
        eventos = new ListAppender<>();
        eventos.start();
        registroDelManejador.addAppender(eventos);
    }

    @AfterEach
    void dejarDeEscuchar() {
        registroDelManejador.detachAppender(eventos);
    }

    @Test
    @DisplayName("una ruta inexistente es 404 RUTA_NO_ENCONTRADA en RFC 7807 con traza")
    void rutaInexistenteEs404() throws Exception {
        mvc.perform(get("/v1/no-existe"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type")
                        .value("https://rutaluvianos.com/errores/ruta-no-encontrada"))
                .andExpect(jsonPath("$.title").value("La dirección no existe"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Esa dirección no existe"))
                .andExpect(jsonPath("$.codigo").value("RUTA_NO_ENCONTRADA"))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")));
    }

    @Test
    @DisplayName("un método no permitido es 405 con cabecera Allow y METODO_NO_PERMITIDO")
    void metodoNoPermitidoEs405ConAllow() throws Exception {
        mvc.perform(post("/prueba/ok"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.ALLOW, containsString("GET")))
                .andExpect(jsonPath("$.type")
                        .value("https://rutaluvianos.com/errores/metodo-no-permitido"))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.codigo").value("METODO_NO_PERMITIDO"))
                .andExpect(jsonPath("$.detail").value("Ese método no se permite en esta dirección"))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")));
    }

    @Test
    @DisplayName("un Accept inaceptable es 406 FORMATO_NO_ACEPTABLE con cuerpo y traza")
    void formatoNoAceptableEs406() throws Exception {
        mvc.perform(get("/prueba/ok").accept(MediaType.APPLICATION_XML))
                .andExpect(status().isNotAcceptable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type")
                        .value("https://rutaluvianos.com/errores/formato-no-aceptable"))
                .andExpect(jsonPath("$.status").value(406))
                .andExpect(jsonPath("$.codigo").value("FORMATO_NO_ACEPTABLE"))
                .andExpect(jsonPath("$.detail")
                        .value("No podemos responder en el formato que pediste"))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")));
    }

    @Test
    @DisplayName("un JSON mal formado es 400 PETICION_INVALIDA sin nombres técnicos de Jackson")
    void jsonMalFormadoEs400SinDetalleTecnico() throws Exception {
        mvc.perform(post("/prueba/cuerpo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\": [esto no es json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("PETICION_INVALIDA"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")))
                .andExpect(content().string(not(containsString("Jackson"))))
                .andExpect(content().string(not(containsString("JsonParseException"))))
                .andExpect(content().string(not(containsString("CuerpoDePrueba"))))
                .andExpect(content().string(not(containsString("HttpMessageNotReadable"))));
    }

    @Test
    @DisplayName("un campo obligatorio vacío es 400 PETICION_INVALIDA sin nombres de clases")
    void campoInvalidoEs400SinDetalleTecnico() throws Exception {
        mvc.perform(post("/prueba/cuerpo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("PETICION_INVALIDA"))
                .andExpect(content().string(not(containsString("MethodArgumentNotValid"))))
                .andExpect(content().string(not(containsString("CuerpoDePrueba"))))
                .andExpect(content().string(allOf(
                        not(containsString("Field error")),
                        not(containsString("ObjectError")))));
    }

    @Test
    @DisplayName("un parámetro obligatorio ausente es 400 PETICION_INVALIDA (decisión 165)")
    void parametroAusenteEs400() throws Exception {
        mvc.perform(get("/prueba/numero"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("PETICION_INVALIDA"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")))
                .andExpect(content().string(not(containsString("MissingServletRequestParameter"))))
                .andExpect(content().string(not(containsString("valor"))));
    }

    @Test
    @DisplayName("un parámetro con tipo inválido es 400 PETICION_INVALIDA (decisión 165)")
    void parametroDeTipoInvalidoEs400() throws Exception {
        mvc.perform(get("/prueba/numero").param("valor", "no-es-un-numero"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("PETICION_INVALIDA"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")))
                .andExpect(content().string(not(containsString("MethodArgumentTypeMismatch"))))
                .andExpect(content().string(not(containsString("Integer"))));
    }

    @Test
    @DisplayName("un Content-Type no soportado es 415 FORMATO_NO_SOPORTADO (decisión 165)")
    void formatoNoSoportadoEs415() throws Exception {
        mvc.perform(post("/prueba/cuerpo")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("nombre=Ana"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type")
                        .value("https://rutaluvianos.com/errores/formato-no-soportado"))
                .andExpect(jsonPath("$.title").value("No podemos aceptar ese formato"))
                .andExpect(jsonPath("$.status").value(415))
                .andExpect(jsonPath("$.codigo").value("FORMATO_NO_SOPORTADO"))
                .andExpect(jsonPath("$.detail").value("No podemos aceptar ese formato de contenido"))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")))
                .andExpect(content().string(not(containsString("MediaType"))))
                .andExpect(content().string(not(containsString("HttpMediaTypeNotSupported"))));
    }

    @Test
    @DisplayName("un cuerpo demasiado grande es 413 CUERPO_DEMASIADO_GRANDE (decisión 165)")
    void cuerpoDemasiadoGrandeEs413() throws Exception {
        mvc.perform(get("/prueba/cuerpo-grande"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type")
                        .value("https://rutaluvianos.com/errores/cuerpo-demasiado-grande"))
                .andExpect(jsonPath("$.title").value("El contenido es demasiado grande"))
                .andExpect(jsonPath("$.status").value(413))
                .andExpect(jsonPath("$.codigo").value("CUERPO_DEMASIADO_GRANDE"))
                .andExpect(jsonPath("$.detail").value("El contenido enviado es demasiado grande"))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")))
                .andExpect(content().string(not(containsString("1024"))))
                .andExpect(content().string(not(containsString("MaxUploadSizeExceeded"))));
    }

    @Test
    @DisplayName("un 404 se registra como WARN, nunca como ERROR (no dispara alertas de 500)")
    void un404NoSeRegistraComoError() throws Exception {
        mvc.perform(get("/v1/no-existe"))
                .andExpect(status().isNotFound());

        assertFalse(eventos.list.isEmpty(), "el 404 debe dejar rastro en el registro");
        assertTrue(eventos.list.stream().noneMatch(evento -> evento.getLevel() == Level.ERROR),
                "un 404 no puede registrarse como ERROR: " + eventos.list);
        assertTrue(eventos.list.stream()
                        .anyMatch(evento -> evento.getLevel() == Level.WARN
                                && evento.getFormattedMessage().contains("RUTA_NO_ENCONTRADA")),
                "el 404 debe quedar como WARN con codigo=RUTA_NO_ENCONTRADA");
    }
}
