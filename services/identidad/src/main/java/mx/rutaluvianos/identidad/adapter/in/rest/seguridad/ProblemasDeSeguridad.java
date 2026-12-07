package mx.rutaluvianos.identidad.adapter.in.rest.seguridad;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.springframework.http.MediaType;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletResponse;

import mx.rutaluvianos.identidad.adapter.in.rest.FiltroDeTraza;
import mx.rutaluvianos.identidad.adapter.in.rest.Problema;

/**
 * Escribe un 401/403 con <strong>el mismo cuerpo RFC 7807</strong> que el resto de la API
 * (docs/59 §2, docs/70 §4).
 *
 * <p>Cuando quien rechaza es Spring Security, la petición <strong>nunca llega a Spring MVC</strong>
 * y por eso no pasa por {@code ManejadorDeErrores}: si aquí no se escribiera el cuerpo, el cliente
 * recibiría el JSON genérico de Spring (o una página HTML). Con esta clase, un 401 de sesión vencida
 * y un 401 de contraseña mala son indistinguibles por su forma.</p>
 *
 * <p>La traza sale de {@link FiltroDeTraza#trazaActual()} (el filtro corre antes que la cadena de
 * seguridad) y viaja también en la cabecera {@code X-Traza}, igual que en las respuestas de MVC.</p>
 *
 * <p>Es un ayudante del borde, sin estado y sin dependencias del núcleo más allá de los textos.</p>
 */
final class ProblemasDeSeguridad {

    private static final String BASE_TIPO = "https://rutaluvianos.com/errores/";

    private ProblemasDeSeguridad() {
    }

    /**
     * Escribe el problema y corta la respuesta.
     *
     * @param respuesta respuesta HTTP a escribir
     * @param json      serializador de la aplicación (el mismo que usa el manejador de errores)
     * @param estado    código HTTP: 401 o 403
     * @param codigo    código estable que lee la app (p. ej. {@code SESION_INVALIDA})
     * @param titulo    resumen corto para la persona
     * @param detalle   texto mostrable
     */
    static void escribir(HttpServletResponse respuesta, ObjectMapper json, int estado,
            String codigo, String titulo, String detalle) throws IOException {
        String traza = FiltroDeTraza.trazaActual();
        respuesta.setStatus(estado);
        respuesta.setHeader(FiltroDeTraza.CABECERA, traza);
        respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        respuesta.setCharacterEncoding(StandardCharsets.UTF_8.name());
        Problema problema = new Problema(
                BASE_TIPO + codigo.toLowerCase(Locale.ROOT).replace('_', '-'),
                titulo,
                estado,
                detalle,
                codigo,
                traza,
                null, null);
        json.writeValue(respuesta.getOutputStream(), problema);
    }
}
