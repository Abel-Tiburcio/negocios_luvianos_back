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
 * El límite de tasa <strong>por usuario</strong> (el {@code sub} del token ya validado).
 *
 * <p>Va dentro de la cadena de seguridad, justo después de autenticar el token y antes de cualquier
 * controlador: una cuenta que se pasa del tope recibe 429 sin que se abra transacción alguna ni se escriba una
 * fila de auditoría. Sin token válido no hay {@code sub}: esa petición ya la cortó la seguridad (401) y el tope
 * por IP la cuenta.</p>
 */
public class FiltroDeLimiteDeTasaPorUsuario extends OncePerRequestFilter {

    static final String PREFIJO = "usuario:";

    private final LimitadorDeTasa limitador;
    private final TopeDeTasa tope;
    private final ObjectMapper json;

    public FiltroDeLimiteDeTasaPorUsuario(LimitadorDeTasa limitador, TopeDeTasa tope, ObjectMapper json) {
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
