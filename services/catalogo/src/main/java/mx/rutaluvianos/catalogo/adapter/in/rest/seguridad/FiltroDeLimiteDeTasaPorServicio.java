package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import mx.rutaluvianos.catalogo.application.dto.TopeDeTasa;
import mx.rutaluvianos.catalogo.application.port.salida.LimitadorDeTasa;
import mx.rutaluvianos.catalogo.domain.error.DemasiadasPeticiones;

/**
 * El límite de tasa de las llamadas entre servicios ({@code /interno/**}), <strong>por servicio</strong> (el {@code sub} del token de
 * servicio ya validado).
 *
 * <p>Va dentro de la cadena interna, justo después de autenticar y antes de cualquier controlador. Un token inválido ya lo cortó la
 * seguridad (401) y NO gasta cupo de nadie: por eso la basura desde la misma IP no puede dejar a un servicio legítimo con 429. El
 * tope por defecto es holgado ({@code 600/min}) y se cambia con {@code CATALOGO_LIMITE_SERVICIO_*}. Responde 429 con
 * {@code Retry-After} y el texto fijo de siempre. Su llave lleva su propio prefijo: nunca choca con la de un usuario ni con la de una
 * IP.</p>
 */
public class FiltroDeLimiteDeTasaPorServicio extends OncePerRequestFilter {

    static final String PREFIJO = "servicio:";

    private final LimitadorDeTasa limitador;
    private final TopeDeTasa tope;
    private final ObjectMapper json;

    public FiltroDeLimiteDeTasaPorServicio(LimitadorDeTasa limitador, TopeDeTasa tope, ObjectMapper json) {
        this.limitador = limitador;
        this.tope = tope;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta,
            FilterChain cadena) throws ServletException, IOException {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (!(autenticacion instanceof JwtAuthenticationToken jwt) || jwt.getToken().getSubject() == null) {
            cadena.doFilter(peticion, respuesta);
            return;
        }
        LimitadorDeTasa.Decision decision = limitador.intentar(PREFIJO + jwt.getToken().getSubject(), tope);
        if (decision.permitida()) {
            cadena.doFilter(peticion, respuesta);
            return;
        }
        respuesta.setHeader("Retry-After", Long.toString(decision.esperar().toSeconds()));
        ProblemasDeSeguridad.escribir(respuesta, json, 429, "DEMASIADAS_PETICIONES",
                "Demasiadas peticiones", DemasiadasPeticiones.MENSAJE);
    }
}
