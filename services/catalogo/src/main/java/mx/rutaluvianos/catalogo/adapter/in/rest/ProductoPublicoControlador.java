package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.FichaPublicaDeProductoRespuesta;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarFichaPublicaDeProducto;

/**
 * {@code GET /v1/catalogo/productos/{id}}: pública, sin sesión (docs/84 §5.1; docs/90 F18). Solo un producto {@code ACTIVO} de un
 * negocio {@code ACTIVO}; todo lo demás es el mismo 404. Lleva las tres rutas de cada foto y nunca el costo.
 */
@RestController
@RequestMapping("/v1/catalogo/productos")
public class ProductoPublicoControlador {

    private final ConsultarFichaPublicaDeProducto consultar;

    public ProductoPublicoControlador(ConsultarFichaPublicaDeProducto consultar) {
        this.consultar = consultar;
    }

    @GetMapping("/{productoId}")
    public FichaPublicaDeProductoRespuesta ficha(@PathVariable UUID productoId) {
        return FichaPublicaDeProductoRespuesta.de(consultar.ejecutar(productoId));
    }
}
