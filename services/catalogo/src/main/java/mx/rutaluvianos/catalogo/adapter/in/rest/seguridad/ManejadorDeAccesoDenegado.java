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
        ProblemasDeSeguridad.escribir(respuesta, json, HttpStatus.FORBIDDEN.value(),
                "ACCESO_DENEGADO", "No puedes hacer eso", "Tu cuenta no tiene permiso para esta acción");
    }
}
