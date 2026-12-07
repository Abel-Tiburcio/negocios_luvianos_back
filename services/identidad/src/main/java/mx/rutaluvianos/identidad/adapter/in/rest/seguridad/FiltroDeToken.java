package mx.rutaluvianos.identidad.adapter.in.rest.seguridad;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.filter.OncePerRequestFilter;

import mx.rutaluvianos.identidad.adapter.in.rest.FiltroDeTraza;
import mx.rutaluvianos.identidad.adapter.in.rest.Problema;
import mx.rutaluvianos.identidad.application.soporte.HuellaDeToken;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;

/**
 * Valida el {@code Authorization: Bearer} y resuelve la sesion (docs/59 seccion 3.6 bis).
 *
 * <p>Los cinco pasos del documento, en orden:</p>
 * <ol>
 *   <li>Si <strong>no</strong> viene cabecera, no corta: hay rutas publicas (registro, codigos,
 *       salud). El endpoint que necesita sesion la exige despues. <strong>Una ruta publica se
 *       resuelve igual aunque llegue un Bearer vencido</strong>: si no, un token viejo en el
 *       telefono impediria volver a entrar (hallazgo de la revision de 6d).</li>
 *   <li>Calcula el <strong>SHA-256</strong> del valor y busca por {@code token_hash}; el valor en
 *       claro nunca se guarda ni se busca.</li>
 *   <li>Rechaza con <strong>401</strong> si no existe, si esta revocada o si vencio.</li>
 *   <li>Si es valida, deja en la peticion <strong>solo</strong> el {@code usuarioId} y el
 *       {@code sesionId}; ni el valor ni la fila entera.</li>
 *   <li><strong>No renueva</strong> el vencimiento: 12 h son 12 h (no hay sesion deslizante).</li>
 * </ol>
 *
 * <p><strong>El 401 sale de un filtro, no del manejador de errores</strong> (un filtro corre antes
 * que Spring MVC), asi que aqui se escribe el mismo cuerpo RFC 7807 de docs/59 seccion 2, con la
 * traza de la peticion.</p>
 *
 * <p><strong>CORS:</strong> el preflight {@code OPTIONS} no lleva credencial y se deja pasar
 * siempre; si no, el navegador nunca llegaria a la peticion real.</p>
 *
 * <p><strong>Cerrar sesion es idempotente:</strong> {@code DELETE /v1/sesiones/actual} no pasa por
 * esta validacion. Si pasara, una sesion ya revocada daria 401 y cerrar dos veces dejaria de ser
 * 204 (docs/59 seccion 3.6); el caso de uso {@code CerrarSesion} ya resuelve ese caso sin revelar
 * si la sesion existia.</p>
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class FiltroDeToken extends OncePerRequestFilter {

    /** Identificador de la persona, unico dato de la sesion que queda en la peticion. */
    public static final String ATRIBUTO_USUARIO = "usuarioId";

    /** Identificador de la sesion, para trazabilidad; no se expone al cliente. */
    public static final String ATRIBUTO_SESION = "sesionId";

    private static final String RUTA_CIERRE = "/v1/sesiones/actual";

    /**
     * Rutas que se resuelven <strong>sin</strong> sesion. Si llegara un Bearer viejo (el que el
     * cliente guardo y ya vencio), el filtro no debe cortarlas: si no, una persona con el token
     * caducado no podria ni volver a entrar (hallazgo de la revision de 6d).
     */
    private static final Set<String> RUTAS_PUBLICAS = Set.of(
            "POST /v1/usuarios",
            "POST /v1/codigos",
            "POST /v1/usuarios/correo/verificacion",
            "POST /v1/usuarios/telefono/verificacion",
            "POST /v1/sesiones",
            "GET /actuador/salud");
    private static final String TIPO_BASE = "https://rutaluvianos.com/errores/";
    private static final String DETALLE = SesionInvalida.MENSAJE;

    private final RepositorioSesiones sesiones;
    private final Reloj reloj;
    private final ObjectMapper json;

    public FiltroDeToken(RepositorioSesiones sesiones, Reloj reloj, ObjectMapper json) {
        this.sesiones = sesiones;
        this.reloj = reloj;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta,
            FilterChain cadena) throws ServletException, IOException {

        // El preflight no lleva credencial: cortarlo aqui romperia todo CORS.
        // Las rutas publicas tampoco: un Bearer viejo no puede impedir volver a entrar.
        if ("OPTIONS".equalsIgnoreCase(peticion.getMethod())
                || esRutaPublica(peticion)
                || esCierreDeSesion(peticion)) {
            cadena.doFilter(peticion, respuesta);
            return;
        }

        String cabecera = peticion.getHeader(HttpHeaders.AUTHORIZATION);
        if (cabecera == null || cabecera.isBlank()) {
            // Ruta publica o endpoint que exigira la sesion mas adelante.
            cadena.doFilter(peticion, respuesta);
            return;
        }

        String valor = TokenBearer.de(cabecera);
        if (valor == null) {
            rechazar(respuesta);
            return;
        }

        Optional<Sesion> encontrada;
        try {
            encontrada = sesiones.buscarPorTokenHash(HuellaDeToken.de(valor));
        } catch (SesionInvalida filaImposible) {
            // Una fila corrupta no puede tumbar la petición con un 500: es una sesión inválida.
            rechazar(respuesta);
            return;
        }
        if (encontrada.isEmpty() || !encontrada.get().estaVigente(reloj.ahora())) {
            rechazar(respuesta);
            return;
        }

        // Solo estos dos datos: ni el valor, ni el dispositivo, ni la IP.
        Sesion sesion = encontrada.get();
        peticion.setAttribute(ATRIBUTO_USUARIO, sesion.usuarioId());
        peticion.setAttribute(ATRIBUTO_SESION, sesion.id());
        // No se toca expira_en: no hay sesion deslizante.
        cadena.doFilter(peticion, respuesta);
    }

    /** Metodo + ruta exactos: no basta la ruta, porque POST y GET a la misma ruta no son iguales. */
    private static boolean esRutaPublica(HttpServletRequest peticion) {
        String clave = "%s %s".formatted(
                peticion.getMethod().toUpperCase(Locale.ROOT), peticion.getRequestURI());
        return RUTAS_PUBLICAS.contains(clave);
    }

    /** El cierre lo resuelve su caso de uso, que es idempotente (docs/59 seccion 3.6). */
    private static boolean esCierreDeSesion(HttpServletRequest peticion) {
        return "DELETE".equalsIgnoreCase(peticion.getMethod())
                && RUTA_CIERRE.equals(peticion.getRequestURI());
    }

    /** Cuerpo RFC 7807 identico al del manejador (docs/59 seccion 2). */
    private void rechazar(HttpServletResponse respuesta) throws IOException {
        String traza = FiltroDeTraza.trazaActual();
        respuesta.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        respuesta.setHeader(FiltroDeTraza.CABECERA, traza);
        respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        respuesta.setCharacterEncoding(StandardCharsets.UTF_8.name());
        Problema problema = new Problema(
                TIPO_BASE + "sesion-invalida",
                "Tu sesión ya no es válida",
                HttpServletResponse.SC_UNAUTHORIZED,
                DETALLE,
                "SESION_INVALIDA",
                traza,
                null, null);
        json.writeValue(respuesta.getOutputStream(), problema);
    }
}
