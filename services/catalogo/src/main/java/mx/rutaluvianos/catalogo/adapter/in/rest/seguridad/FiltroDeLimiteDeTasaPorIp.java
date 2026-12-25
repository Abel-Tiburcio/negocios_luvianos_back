package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.io.IOException;

import org.springframework.http.HttpMethod;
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
 * El límite de tasa <strong>por IP</strong> en toda la API (todo menos {@code GET /actuator/health}).
 *
 * <p><strong>Corre antes que la seguridad y que los controladores</strong> (se registra con orden más alto que el
 * de Spring Security; ver {@code ConfiguracionDeLimiteDeTasa}): una petición pasada del tope ni siquiera valida
 * el token (no martilla el JWKS de `identidad`), ni toca la base ni la auditoría. Responde <strong>429</strong> con
 * {@code Retry-After}, el código {@code DEMASIADAS_PETICIONES} y un cuerpo genérico: no dice la IP, ni el tope,
 * ni cuál límite fue. <strong>No deja fila de auditoría.</strong></p>
 *
 * <p>La IP la resuelve {@link ResolvedorDeIp}: la de la conexión, o {@code CF-Connecting-IP} solo si el
 * despliegue declaró que confía en su proxy ({@code CATALOGO_PROXY_CONFIABLE=true}).</p>
 */
public class FiltroDeLimiteDeTasaPorIp extends OncePerRequestFilter {

    /** Prefijo de la llave: una IP nunca choca con la llave de un usuario. */
    static final String PREFIJO = "ip:";

    private final LimitadorDeTasa limitador;
    private final TopeDeTasa tope;
    private final ResolvedorDeIp resolvedor;
    private final ObjectMapper json;

    public FiltroDeLimiteDeTasaPorIp(LimitadorDeTasa limitador, TopeDeTasa tope, ResolvedorDeIp resolvedor,
            ObjectMapper json) {
        this.limitador = limitador;
        this.tope = tope;
        this.resolvedor = resolvedor;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta,
            FilterChain cadena) throws ServletException, IOException {
        if (esSalud(peticion) || esInterna(peticion)) {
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

    /**
     * Las llamadas entre servicios ({@code /interno/**}) no cuentan en el tope por IP: los servicios llegan desde pocas IP y una
     * ráfaga de basura desde la misma IP dejaría a `pedidos` con 429. Tienen su propio tope por {@code sub}, DESPUÉS de autenticar
     * (ver {@link FiltroDeLimiteDeTasaPorServicio}). Se lee la ruta que Tomcat ya normalizó: una variante ({@code /Interno/},
     * {@code //interno/}) no cae aquí y sí cuenta por IP.
     */
    static boolean esInterna(HttpServletRequest peticion) {
        String servlet = peticion.getServletPath() == null ? "" : peticion.getServletPath();
        String info = peticion.getPathInfo() == null ? "" : peticion.getPathInfo();
        return (servlet + info).startsWith("/interno/");
    }

    /** La salud nunca se limita: el monitor no debe ver un 429. Se lee la ruta que Tomcat ya normalizó. */
    private static boolean esSalud(HttpServletRequest peticion) {
        if (!HttpMethod.GET.matches(peticion.getMethod())) {
            return false;
        }
        String servlet = peticion.getServletPath() == null ? "" : peticion.getServletPath();
        String info = peticion.getPathInfo() == null ? "" : peticion.getPathInfo();
        return "/actuator/health".equals(servlet + info);
    }
}
