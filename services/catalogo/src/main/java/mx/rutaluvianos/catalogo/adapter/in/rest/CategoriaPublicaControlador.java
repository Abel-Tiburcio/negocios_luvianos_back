package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ArbolPublicoRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ArbolPublicoRespuesta.AtributoPublico;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ArbolPublicoRespuesta.CategoriaPublica;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarCategorias;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.valor.NodoDelArbol;

/**
 * {@code GET /v1/catalogo/categorias}: pública, sin sesión (docs/84 §5.1). Solo categorías abiertas, con sus
 * atributos; lo cerrado y lo prohibido no sale, ni su nombre. Sin ids internos de administración ni auditoría.
 */
@RestController
@RequestMapping("/v1/catalogo/categorias")
public class CategoriaPublicaControlador {

    private final ConsultarCategorias consultar;

    public CategoriaPublicaControlador(ConsultarCategorias consultar) {
        this.consultar = consultar;
    }

    @GetMapping
    public ArbolPublicoRespuesta arbol() {
        return new ArbolPublicoRespuesta(consultar.publico().stream().map(CategoriaPublicaControlador::aRespuesta).toList());
    }

    private static CategoriaPublica aRespuesta(NodoDelArbol nodo) {
        List<AtributoPublico> atributos = new java.util.ArrayList<>();
        nodo.heredados().forEach(a -> atributos.add(atributo(a, true)));
        nodo.propios().forEach(a -> atributos.add(atributo(a, false)));
        return new CategoriaPublica(nodo.categoria().id().toString(), nodo.categoria().nombre().texto(), atributos,
                nodo.hijas().stream().map(CategoriaPublicaControlador::aRespuesta).toList());
    }

    private static AtributoPublico atributo(AtributoDeCategoria a, boolean heredado) {
        return new AtributoPublico(a.nombre().texto(), a.nivel().name(), a.obligatorio(), a.visibleEnFiltro(), heredado);
    }
}
