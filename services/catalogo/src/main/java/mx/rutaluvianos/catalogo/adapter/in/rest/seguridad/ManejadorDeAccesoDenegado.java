package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.io.IOException;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** El 403 de la cadena de seguridad con el cuerpo RFC 7807 de siempre ({@code ACCESO_DENEGADO}). */
public class ManejadorDeAccesoDenegado implements AccessDeniedHandler {

    private final ObjectMapper json;

    public ManejadorDeAccesoDenegado(ObjectMapper json) {
        this.json = Objects.requireNonNull(json, "El serializador de JSON es obligatorio");
    }

    @Override
    public void handle(HttpServletRequest peticion, HttpServletResponse respuesta,
            AccessDeniedException error) throws IOException {
        if (Boolean.TRUE.equals(peticion.getAttribute(AutorizacionDeAdministracion.ATRIBUTO_SESION_NO_VALIDA))) {
            ProblemasDeSeguridad.escribir(respuesta, json, HttpStatus.UNAUTHORIZED.value(),
                    "SESION_INVALIDA", "Tu sesión ya no es válida", PuntoDeEntradaNoAutenticado.MENSAJE);
            return;
        }
        if (Boolean.TRUE.equals(peticion.getAttribute(AutorizacionDeAdministracion.ATRIBUTO_FALTA_EL_SEGUNDO_PASO))) {
            ProblemasDeSeguridad.escribir(respuesta, json, HttpStatus.FORBIDDEN.value(),
                    "SEGUNDO_PASO_REQUERIDO", "Falta el segundo paso", "Completa el segundo paso para entrar aquí");
            return;
        }
        ProblemasDeSeguridad.escribir(respuesta, json, HttpStatus.FORBIDDEN.value(),
                "ACCESO_DENEGADO", "No puedes hacer eso", "Tu cuenta no tiene permiso para esta acción");
    }
}
