package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.io.IOException;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * El <strong>401</strong> de la cadena de seguridad, con el mismo cuerpo que `identidad`
 * ({@code SESION_INVALIDA}). Se dispara igual sin cabecera, con un Bearer que no es un JWT válido, con
 * un token vencido, con firma o algoritmo malos, con un {@code kid} desconocido y <strong>cuando no se
 * pudo leer el JWKS</strong> (falla cerrada). No distingue el motivo a propósito.
 */
public class PuntoDeEntradaNoAutenticado implements AuthenticationEntryPoint {

    /** Mismo texto que el 401 de `identidad`. */
    static final String MENSAJE = "No pudimos abrir tu sesión. Intenta de nuevo";

    private final ObjectMapper json;

    public PuntoDeEntradaNoAutenticado(ObjectMapper json) {
        this.json = Objects.requireNonNull(json, "El serializador de JSON es obligatorio");
    }

    @Override
    public void commence(HttpServletRequest peticion, HttpServletResponse respuesta,
            AuthenticationException error) throws IOException {
        ProblemasDeSeguridad.escribir(respuesta, json, HttpStatus.UNAUTHORIZED.value(),
                "SESION_INVALIDA", "Tu sesión ya no es válida", MENSAJE);
    }
}
