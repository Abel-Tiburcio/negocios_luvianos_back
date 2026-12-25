package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.util.List;
import java.util.Map;

import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.PaginaDeProductosRespuesta;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeBusqueda;
import mx.rutaluvianos.catalogo.application.port.entrada.BuscarProductos;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;

/**
 * {@code GET /v1/catalogo/productos}: la búsqueda pública, sin sesión (docs/84 §5.1; docs/93). Aquí solo se leen los parámetros: lo
 * demás (revisarlos, consultar) es del caso de uso. Los parámetros que no se conocen se ignoran; uno conocido repetido es 400
 * ({@code atr} es el único que puede repetirse). Ningún error repite lo recibido.
 */
@RestController
@RequestMapping("/v1/catalogo/productos")
public class BusquedaPublicaControlador {

    private final BuscarProductos buscar;

    public BusquedaPublicaControlador(BuscarProductos buscar) {
        this.buscar = buscar;
    }

    @GetMapping
    public PaginaDeProductosRespuesta buscar(@RequestParam MultiValueMap<String, String> parametros) {
        SolicitudDeBusqueda solicitud = new SolicitudDeBusqueda(unico(parametros, "q"), unico(parametros, "categoria"),
                parametros.getOrDefault("atr", List.of()), unico(parametros, "precio_min"), unico(parametros, "precio_max"),
                unico(parametros, "zona"), unico(parametros, "orden"), unico(parametros, "pagina"), unico(parametros, "tamano"));
        return PaginaDeProductosRespuesta.de(buscar.ejecutar(solicitud));
    }

    /** El valor del parámetro, {@code null} si no vino; más de un valor es 400 sin decir cuál. */
    private static String unico(Map<String, List<String>> parametros, String nombre) {
        List<String> valores = parametros.get(nombre);
        if (valores == null || valores.isEmpty()) {
            return null;
        }
        if (valores.size() > 1) {
            throw new SolicitudDeCatalogoInvalida("Un parámetro de la búsqueda viene repetido");
        }
        return valores.getFirst();
    }
}
