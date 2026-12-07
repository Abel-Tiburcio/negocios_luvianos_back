package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Locale;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;
import mx.rutaluvianos.identidad.domain.error.CredencialesInvalidas;
import mx.rutaluvianos.identidad.domain.error.CuentaBloqueada;
import mx.rutaluvianos.identidad.domain.error.DemasiadosEnvios;
import mx.rutaluvianos.identidad.domain.error.DemasiadosIntentos;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.error.SesionRevocada;
import mx.rutaluvianos.identidad.domain.error.SesionVencida;

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

/**
 * Contrato HTTP del {@link ManejadorDeErrores} (docs/59 §2 y §6).
 *
 * <p>Cubre las 27 excepciones de {@code domain/error} más los 500 inesperados. Comprueba estado,
 * {@code codigo} estable, {@code type}, {@code detail} mostrable y que el 500 no filtra el
 * mensaje técnico.</p>
 *
 * <p><strong>Sin seguridad a propósito:</strong> la rebanada no carga la cadena de seguridad; con
 * Security en el classpath, su cadena por defecto devolvería 401 y el manejador nunca se
 * ejecutaría. El 401/403 de la cadena se prueba en {@code JwtApiTest} (docs/70 §4).</p>
 */
@WebMvcTest(controllers = ControladorDePrueba.class,
        excludeAutoConfiguration = SecurityAutoConfiguration.class)
@AutoConfigureMockMvc
class ManejadorDeErroresTest {

    @Autowired
    private MockMvc mvc;

    /** caso, HTTP esperado, código estable, detalle mostrable. */
    static Stream<Arguments> erroresDeDominio() {
        return Stream.of(
                Arguments.of("nombre", 400, "NOMBRE_INVALIDO",
                        "El nombre solo puede tener letras"),
                Arguments.of("correo", 400, "CORREO_INVALIDO",
                        "Revisa tu correo e intenta de nuevo"),
                Arguments.of("telefono", 400, "TELEFONO_INVALIDO",
                        "El teléfono debe tener 10 dígitos"),
                Arguments.of("contrasena", 400, "CONTRASENA_DEBIL",
                        "La contraseña debe tener al menos 10"),
                Arguments.of("monto", 400, "MONTO_INVALIDO",
                        "El monto debe ser mayor que cero"),
                Arguments.of("calificacion", 400, "CALIFICACION_INVALIDA",
                        "La calificación va de 1 a 5"),
                Arguments.of("fecha-nacimiento", 400, "FECHA_NACIMIENTO_INVALIDA",
                        "La fecha no puede estar en el futuro"),
                Arguments.of("fecha-requerida", 400, "FECHA_NACIMIENTO_REQUERIDA",
                        "Falta la fecha de nacimiento"),
                // Los cuatro códigos de acceso comparten código y mensaje (docs/54 §6.5).
                Arguments.of("codigo", 400, "CODIGO_INVALIDO", CodigoInvalido.MENSAJE),
                Arguments.of("codigo-vencido", 400, "CODIGO_INVALIDO", CodigoInvalido.MENSAJE),
                Arguments.of("codigo-agotado", 400, "CODIGO_INVALIDO", CodigoInvalido.MENSAJE),
                Arguments.of("codigo-usado", 400, "CODIGO_INVALIDO", CodigoInvalido.MENSAJE),
                Arguments.of("correo-registrado", 409, "CORREO_YA_REGISTRADO",
                        "Ese correo ya tiene una cuenta"),
                Arguments.of("telefono-registrado", 409, "TELEFONO_YA_REGISTRADO",
                        "Ese teléfono ya tiene una cuenta"),
                Arguments.of("transicion", 409, "ESTADO_INVALIDO",
                        "Ese cambio de estado no se permite"),
                Arguments.of("motivo", 409, "ESTADO_INVALIDO", "Escribe el motivo"),
                Arguments.of("hash", 409, "ESTADO_INVALIDO",
                        "La contraseña debe guardarse cifrada"),
                Arguments.of("concurrencia", 409, "DATOS_DESACTUALIZADOS",
                        ConcurrenciaEnConflicto.MENSAJE),
                Arguments.of("credenciales", 401, "CREDENCIALES_INVALIDAS",
                        CredencialesInvalidas.MENSAJE),
                Arguments.of("sesion", 401, "SESION_INVALIDA", SesionInvalida.MENSAJE),
                Arguments.of("sesion-vencida", 401, "SESION_INVALIDA", SesionVencida.MENSAJE),
                Arguments.of("sesion-revocada", 401, "SESION_INVALIDA", SesionRevocada.MENSAJE),
                Arguments.of("bloqueada", 403, "CUENTA_BLOQUEADA", CuentaBloqueada.MENSAJE),
                Arguments.of("no-activo", 403, "CUENTA_BLOQUEADA",
                        "Tu cuenta todavía no está activa"),
                Arguments.of("intentos", 429, "DEMASIADOS_INTENTOS",
                        DemasiadosIntentos.MENSAJE),
                Arguments.of("envios", 429, "DEMASIADOS_ENVIOS", DemasiadosEnvios.MENSAJE));
    }

    @ParameterizedTest(name = "{0} → {1} {2}")
    @MethodSource("erroresDeDominio")
    @DisplayName("cada error de dominio sale con su HTTP, su código y application/problem+json")
    void traduceLaJerarquiaDeErrorDominio(String caso, int estado, String codigo, String detalle)
            throws Exception {
        String tipoEsperado = "https://rutaluvianos.com/errores/"
                + codigo.toLowerCase(Locale.ROOT).replace('_', '-');

        mvc.perform(get("/prueba/{caso}", caso))
                .andExpect(status().is(estado))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value(tipoEsperado))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.status").value(estado))
                .andExpect(jsonPath("$.detail").value(detalle))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.codigo").value(matchesPattern("[A-Z_]+")))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")));
    }

    @Test
    @DisplayName("ConcurrenciaEnConflicto es 409 DATOS_DESACTUALIZADOS")
    void laConcurrenciaSeResponde409ConDatosDesactualizados() throws Exception {
        mvc.perform(get("/prueba/concurrencia"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("DATOS_DESACTUALIZADOS"))
                .andExpect(jsonPath("$.detail").value(ConcurrenciaEnConflicto.MENSAJE));
    }

    @Test
    @DisplayName("los 429 llevan reintentarEnSegundos; los demás errores no")
    void soloLos429LlevanTiempoDeEspera() throws Exception {
        mvc.perform(get("/prueba/intentos"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.reintentarEnSegundos").value(900));
        mvc.perform(get("/prueba/envios"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.reintentarEnSegundos").value(3600));
        mvc.perform(get("/prueba/correo"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.reintentarEnSegundos").doesNotExist())
                .andExpect(jsonPath("$.requiereCaptcha").doesNotExist());
    }

    @Test
    @DisplayName("el 429 dice si hace falta captcha (decisión 185)")
    void el429DiceSiHaceFaltaCaptcha() throws Exception {
        // 5 fallos: solo hay que esperar.
        mvc.perform(get("/prueba/intentos"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.reintentarEnSegundos").value(900))
                .andExpect(jsonPath("$.requiereCaptcha").value(false));
        // 10 fallos: además del captcha.
        mvc.perform(get("/prueba/intentos-captcha"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.reintentarEnSegundos").value(3600))
                .andExpect(jsonPath("$.requiereCaptcha").value(true));
    }

    @Test
    @DisplayName("el 500 no filtra el mensaje técnico y conserva la traza")
    void elErrorInesperadoNoFiltraDetalleTecnico() throws Exception {
        mvc.perform(get("/prueba/inesperado"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("ERROR_INTERNO"))
                .andExpect(jsonPath("$.title").value("Algo salió mal"))
                .andExpect(jsonPath("$.detail").value("Algo salió mal. Intenta de nuevo"))
                .andExpect(jsonPath("$.traza").value(matchesPattern("[0-9a-f]{8}")))
                .andExpect(content().string(not(containsString("secreto"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))));
    }

    @Test
    @DisplayName("IllegalArgumentException también es 500 sin detalle técnico (docs/59 §2)")
    void elErrorDeProgramacionTambienEs500SinDetalle() throws Exception {
        mvc.perform(get("/prueba/ilegal"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.codigo").value("ERROR_INTERNO"))
                .andExpect(jsonPath("$.detail").value("Algo salió mal. Intenta de nuevo"))
                .andExpect(content().string(not(containsString("secreto"))))
                .andExpect(content().string(not(containsString("IllegalArgumentException"))));
    }
}
