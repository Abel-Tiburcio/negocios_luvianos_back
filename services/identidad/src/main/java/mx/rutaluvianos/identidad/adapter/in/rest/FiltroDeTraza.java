package mx.rutaluvianos.identidad.adapter.in.rest;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Locale;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Asigna una traza corta a cada petición (docs/59 §2 y §4).
 *
 * <p>La traza son <strong>8 hex</strong> aleatorios. Se pone en la cabecera {@code X-Traza} de la
 * respuesta, en el {@link MDC} (para que salga en cada línea de registro de la petición) y, si hay
 * error, en el campo {@code traza} del cuerpo RFC 7807. Con eso soporte cruza lo que vio la
 * persona con el registro del servidor sin pedir capturas.</p>
 *
 * <p>Nunca se registra el cuerpo, la contraseña ni el token: el filtro no los toca.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class FiltroDeTraza extends OncePerRequestFilter {

    /** Cabecera de respuesta donde viaja la traza. */
    public static final String CABECERA = "X-Traza";

    /** Clave del {@link MDC}; también la usa el patrón de log de application.yml. */
    public static final String CLAVE_MDC = "traza";

    private static final SecureRandom AZAR = new SecureRandom();

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta,
            FilterChain cadena) throws ServletException, IOException {
        String traza = nuevaTraza();
        MDC.put(CLAVE_MDC, traza);
        respuesta.setHeader(CABECERA, traza);
        try {
            cadena.doFilter(peticion, respuesta);
        } finally {
            MDC.remove(CLAVE_MDC);
        }
    }

    /** Traza nueva: 8 dígitos hexadecimales en minúscula (p. ej. {@code 3f2a1c9e}). */
    public static String nuevaTraza() {
        return String.format(Locale.ROOT, "%08x", AZAR.nextInt());
    }

    /**
     * Traza de la petición en curso; si alguien invoca el manejador sin pasar por el filtro
     * (pruebas unitarias, por ejemplo), se devuelve una nueva en vez de {@code null}.
     */
    public static String trazaActual() {
        String traza = MDC.get(CLAVE_MDC);
        return traza != null ? traza : nuevaTraza();
    }
}
