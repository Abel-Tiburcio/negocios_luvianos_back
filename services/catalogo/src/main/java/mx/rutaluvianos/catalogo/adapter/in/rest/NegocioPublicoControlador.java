package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.FichaPublicaRespuesta;
import mx.rutaluvianos.catalogo.application.dto.FichaPublicaDeNegocio;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarFichaDeNegocio;

/**
 * {@code GET /v1/catalogo/negocios/{id}}: pública, sin sesión. Solo negocios {@code ACTIVO}; uno inexistente, en borrador,
 * en revisión o suspendido dan el mismo 404. La respuesta no tiene teléfono, dueño ni nada interno.
 */
@RestController
@RequestMapping("/v1/catalogo/negocios")
public class NegocioPublicoControlador {

    private final ConsultarFichaDeNegocio consultar;

    public NegocioPublicoControlador(ConsultarFichaDeNegocio consultar) {
        this.consultar = consultar;
    }

    @GetMapping("/{negocioId}")
    public FichaPublicaRespuesta ficha(@PathVariable UUID negocioId) {
        FichaPublicaDeNegocio f = consultar.ejecutar(negocioId);
        return new FichaPublicaRespuesta(f.id(), f.nombreComercial(), f.descripcion(), f.logoUrl(),
                f.categoriaId() == null ? null : new FichaPublicaRespuesta.Categoria(f.categoriaId(), f.categoriaNombre()),
                f.municipioId());
    }
}
