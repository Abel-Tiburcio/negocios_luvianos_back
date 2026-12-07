package mx.rutaluvianos.identidad.adapter.in.rest.seguridad;

import java.io.IOException;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import mx.rutaluvianos.identidad.domain.error.SesionInvalida;

/**
 * El <strong>401</strong> de la cadena de seguridad, con el cuerpo de siempre (docs/70 §4).
 *
 * <p>Se dispara en tres casos, y los tres tienen que verse igual: sin cabecera {@code Authorization},
 * con un Bearer que no es un JWT válido y con un JWT vencido o con la firma cambiada. El cuerpo es
 * {@code SESION_INVALIDA} con la traza de la petición, idéntico al que produce
 * {@code ManejadorDeErrores} cuando el error viene del dominio (docs/59 §2).</p>
 *
 * <p>No distingue el motivo a propósito: decir «tu token venció» o «la firma no coincide» le sirve
 * más a quien está probando que a la persona.</p>
 */
public class PuntoDeEntradaNoAutenticado implements AuthenticationEntryPoint {

    private final ObjectMapper json;

    public PuntoDeEntradaNoAutenticado(ObjectMapper json) {
        this.json = Objects.requireNonNull(json, "El serializador de JSON es obligatorio");
    }

    @Override
    public void commence(HttpServletRequest peticion, HttpServletResponse respuesta,
            AuthenticationException error) throws IOException {
        ProblemasDeSeguridad.escribir(respuesta, json, HttpStatus.UNAUTHORIZED.value(),
                "SESION_INVALIDA", "Tu sesión ya no es válida", SesionInvalida.MENSAJE);
    }
}
