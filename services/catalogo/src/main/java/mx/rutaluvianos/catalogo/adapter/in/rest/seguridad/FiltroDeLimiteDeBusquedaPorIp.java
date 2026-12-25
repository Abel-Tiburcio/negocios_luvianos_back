package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.io.IOException;

import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import mx.rutaluvianos.catalogo.adapter.in.rest.ResolvedorDeIp;
import mx.rutaluvianos.catalogo.application.dto.TopeDeTasa;
import mx.rutaluvianos.catalogo.application.port.salida.LimitadorDeTasa;
import mx.rutaluvianos.catalogo.domain.error.DemasiadasPeticiones;

/**
 * El tope PROPIO de la búsqueda pública por IP (docs/93 B19: 60 por minuto por defecto), además del tope general por IP de toda la
 * API. La búsqueda es la ruta pública más cara: tiene su propia llave ({@code busqueda:<ip>}) para que otras llamadas no gasten su
 * cupo y ella no gaste el de las demás.
 *
 * <p>Reutiliza el limitador y el resolvedor de IP de siempre: la IP es la de la conexión; {@code X-Forwarded-For}, {@code
 * Forwarded} y {@code X-Real-IP} nunca se leen, y {@code CF-Connecting-IP} solo con {@code CATALOGO_PROXY_CONFIABLE=true}. Corre
 * antes que la seguridad y que cualquier controlador: una petición pasada del tope no abre transacción ni toca la base. Responde
 * 429 con {@code Retry-After} y un cuerpo genérico (no dice la IP ni el tope). No escribe auditoría y no registra la IP ni lo
 * buscado.</p>
 */
public class FiltroDeLimiteDeBusquedaPorIp extends OncePerRequestFilter {

    /** Prefijo de la llave: la búsqueda de una IP nunca choca con su tope general ni con el de un usuario. */
    static final String PREFIJO = "busqueda:";

    private final LimitadorDeTasa limitador;
    private final TopeDeTasa tope;
    private final ResolvedorDeIp resolvedor;
    private final ObjectMapper json;

    public FiltroDeLimiteDeBusquedaPorIp(LimitadorDeTasa limitador, TopeDeTasa tope, ResolvedorDeIp resolvedor,
            ObjectMapper json) {
        this.limitador = limitador;
        this.tope = tope;
        this.resolvedor = resolvedor;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta,
            FilterChain cadena) throws ServletException, IOException {
        if (!RutaDeBusquedaPublica.es(peticion)) {
            cadena.doFilter(peticion, respuesta);
            return;
        }
        LimitadorDeTasa.Decision decision = limitador.intentar(PREFIJO + resolvedor.ipDe(peticion), tope);
        if (decision.permitida()) {
            cadena.doFilter(peticion, respuesta);
            return;
        }
        respuesta.setHeader("Retry-After", Long.toString(decision.esperar().toSeconds()));
        ProblemasDeSeguridad.escribir(respuesta, json, 429, "DEMASIADAS_PETICIONES",
                "Demasiadas peticiones", DemasiadasPeticiones.MENSAJE);
    }
}
