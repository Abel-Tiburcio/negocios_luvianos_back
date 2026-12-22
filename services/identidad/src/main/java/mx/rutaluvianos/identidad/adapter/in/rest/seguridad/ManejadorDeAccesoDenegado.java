package mx.rutaluvianos.identidad.adapter.in.rest.seguridad;

import java.io.IOException;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * El <strong>403</strong> de la cadena de seguridad, con el mismo cuerpo RFC 7807 (docs/70 §4).
 *
 * <p>Significa «te reconozco, pero tu cuenta no puede hacer esto»: es distinto de un 401 («no sé
 * quién eres»), y la app decide la pantalla por el código. El código es {@code ACCESO_DENEGADO},
 * que no existía porque hasta hoy los 403 solo venían de una cuenta bloqueada
 * ({@code CUENTA_BLOQUEADA}) o inactiva, y esos los sigue produciendo el dominio.</p>
 *
 * <p><strong>Hoy no se alcanza:</strong> en 7b-1 la única regla es «autenticado sí o sí» y no hay
 * permisos por rol (llegan en 7a). Existe porque, en cuanto haya roles, el rechazo por falta de
 * permiso tiene que salir con este cuerpo y no con el HTML de Spring; y porque el contrato
 * (docs/70 §4) pide que 401 y 403 los escriba el mismo estilo.</p>
 */
public class ManejadorDeAccesoDenegado implements AccessDeniedHandler {

    private final ObjectMapper json;

    public ManejadorDeAccesoDenegado(ObjectMapper json) {
        this.json = Objects.requireNonNull(json, "El serializador de JSON es obligatorio");
    }

    @Override
    public void handle(HttpServletRequest peticion, HttpServletResponse respuesta,
            AccessDeniedException error) throws IOException {
        // La decisión de AutorizacionDeSegundoPaso deja esta marca: el 403 es por el segundo paso, no
        // por un permiso, y la app debe mandar a la persona a completarlo (docs/83 S22).
        if (peticion != null && Boolean.TRUE.equals(peticion.getAttribute(
                AutorizacionDeSegundoPaso.ATRIBUTO_FALTA_EL_SEGUNDO_PASO))) {
            ProblemasDeSeguridad.escribir(respuesta, json, HttpStatus.FORBIDDEN.value(),
                    "SEGUNDO_PASO_REQUERIDO", "Falta el segundo paso",
                    SegundoPasoRequerido.MENSAJE);
            return;
        }
        ProblemasDeSeguridad.escribir(respuesta, json, HttpStatus.FORBIDDEN.value(),
                "ACCESO_DENEGADO", "No puedes hacer eso",
                "Tu cuenta no tiene permiso para esta acción");
    }
}
