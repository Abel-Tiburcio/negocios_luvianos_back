package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import org.springframework.http.HttpMethod;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Reconoce la petición a la búsqueda pública ({@code GET} o {@code HEAD} a {@code /v1/catalogo/productos}). Lo usan el límite de
 * tasa propio de la búsqueda y la lectura del token: la búsqueda no cambia con quien pregunta (docs/93 B17), así que ni siquiera lee
 * su {@code Authorization}. Se mira la ruta que Tomcat ya normalizó (sin {@code ;parametros}) y no se parte con {@code startsWith}:
 * {@code /v1/catalogo/productos/<id>} es la ficha y sigue su camino.
 */
final class RutaDeBusquedaPublica {

    /** La ruta pública de la búsqueda. */
    static final String RUTA = "/v1/catalogo/productos";

    private RutaDeBusquedaPublica() {
    }

    static boolean es(HttpServletRequest peticion) {
        String metodo = peticion.getMethod();
        if (!HttpMethod.GET.matches(metodo) && !HttpMethod.HEAD.matches(metodo)) {
            return false;
        }
        String servlet = peticion.getServletPath() == null ? "" : peticion.getServletPath();
        String info = peticion.getPathInfo() == null ? "" : peticion.getPathInfo();
        return RUTA.equals(servlet + info);
    }
}
