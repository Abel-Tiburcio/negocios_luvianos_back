package mx.rutaluvianos.identidad.adapter.in.rest.seguridad;

import java.io.IOException;
import java.util.Set;

import org.springframework.http.HttpMethod;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import mx.rutaluvianos.identidad.adapter.in.rest.ResolvedorDeIp;
import mx.rutaluvianos.identidad.application.dto.TopeDeTasa;
import mx.rutaluvianos.identidad.application.port.salida.LimitadorDeTasa;
import mx.rutaluvianos.identidad.domain.error.DemasiadasPeticiones;

/**
 * El límite de tasa <strong>por IP</strong> en las rutas públicas (decisión 271, docs/85 §5, R1 a R6, R10 a R12).
 *
 * <p><strong>Corre antes que la seguridad y que los controladores</strong> (se registra con orden más alto que el
 * de Spring Security, que va en -100; ver {@code ConfiguracionDeLimiteDeTasa}; no es {@code @Component} para
 * que las pruebas de capa web no lo exijan): una petición pasada del tope ni siquiera llega a validar un
 * token ni a tocar la base. Responde <strong>429</strong> con {@code Retry-After}, el código
 * {@code DEMASIADAS_PETICIONES} y un cuerpo genérico: no dice la IP, ni el tope, ni cuál límite fue (R10).
 * <strong>No deja fila de auditoría</strong> (R12, decisión 274): la tabla es inmutable y un anónimo no
 * debe poder inflarla.</p>
 *
 * <p>Solo las rutas listadas, por método y ruta exactos: salud y JWKS <strong>nunca</strong> se limitan
 * (R11) y tampoco las rutas con sesión (el tope por persona vive en los casos de uso). El tope es un solo
 * cupo por IP para todas las rutas públicas juntas; los números salen de la configuración (R13).</p>
 *
 * <p>La ruta se lee de la ruta que Tomcat ya normalizó ({@code servletPath} + {@code pathInfo}, sin
 * {@code ;parametros} ni {@code ..}), no de la cadena cruda de la URL, para que una variante de la ruta no
 * escape del filtro. La IP la resuelve {@link ResolvedorDeIp}: la de la conexión, o {@code CF-Connecting-IP}
 * solo si el despliegue declaró que confía en su proxy.</p>
 */
public class FiltroDeLimiteDeTasa extends OncePerRequestFilter {

    /** Rutas públicas que se limitan por IP (todas {@code POST}). Docs/85 §5. */
    static final Set<String> RUTAS_LIMITADAS = Set.of(
            "/v1/usuarios",
            "/v1/codigos",
            "/v1/sesiones",
            "/v1/sesiones/refrescar",
            "/v1/usuarios/correo/verificacion",
            "/v1/usuarios/telefono/verificacion",
            "/v1/contrasena/restablecimiento",
            "/v1/invitaciones/aceptar");

    /** Prefijo de la llave: una IP nunca choca con la llave de un correo o de quien invita. */
    private static final String PREFIJO = "ip:";

    private final LimitadorDeTasa limitador;
    private final TopeDeTasa topePorIp;
    private final ResolvedorDeIp resolvedor;
    private final ObjectMapper json;

    public FiltroDeLimiteDeTasa(LimitadorDeTasa limitador,
            TopeDeTasa topePorIp,
            ResolvedorDeIp resolvedor, ObjectMapper json) {
        this.limitador = limitador;
        this.topePorIp = topePorIp;
        this.resolvedor = resolvedor;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta,
            FilterChain cadena) throws ServletException, IOException {
        if (!seLimita(peticion)) {
            cadena.doFilter(peticion, respuesta);
            return;
        }
        LimitadorDeTasa.Decision decision = limitador.intentar(PREFIJO + resolvedor.ipDe(peticion), topePorIp);
        if (decision.permitida()) {
            cadena.doFilter(peticion, respuesta);
            return;
        }
        respuesta.setHeader("Retry-After", Long.toString(decision.esperar().toSeconds()));
        ProblemasDeSeguridad.escribir(respuesta, json, 429, "DEMASIADAS_PETICIONES",
                "Demasiadas peticiones", DemasiadasPeticiones.MENSAJE);
    }

    private static boolean seLimita(HttpServletRequest peticion) {
        if (!HttpMethod.POST.matches(peticion.getMethod())) {
            return false;
        }
        return RUTAS_LIMITADAS.contains(rutaNormalizada(peticion));
    }

    /** Ruta ya normalizada por el contenedor, sin barras finales: {@code /v1/codigos/} cuenta como {@code /v1/codigos}. */
    static String rutaNormalizada(HttpServletRequest peticion) {
        String servlet = peticion.getServletPath() == null ? "" : peticion.getServletPath();
        String info = peticion.getPathInfo() == null ? "" : peticion.getPathInfo();
        String ruta = servlet + info;
        while (ruta.length() > 1 && ruta.endsWith("/")) {
            ruta = ruta.substring(0, ruta.length() - 1);
        }
        return ruta;
    }
}
