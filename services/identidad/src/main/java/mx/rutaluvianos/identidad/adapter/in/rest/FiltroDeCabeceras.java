package mx.rutaluvianos.identidad.adapter.in.rest;

import java.io.IOException;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Cabeceras de seguridad de la propia API (docs/59 §4).
 *
 * <p>Van antes que la traza en la cadena para que también las lleven las respuestas de error y
 * los preflight de CORS. No incluye HSTS: el TLS termina en el proxy y esa cabecera se pone allí,
 * donde sí se sabe si la petición llegó por HTTPS.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class FiltroDeCabeceras extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta,
            FilterChain cadena) throws ServletException, IOException {
        respuesta.setHeader("X-Content-Type-Options", "nosniff");
        respuesta.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        cadena.doFilter(peticion, respuesta);
    }
}
