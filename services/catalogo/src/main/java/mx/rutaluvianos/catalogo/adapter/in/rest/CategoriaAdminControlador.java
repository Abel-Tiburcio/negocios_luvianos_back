package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ArbolAdminRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ArbolAdminRespuesta.AtributoAdmin;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ArbolAdminRespuesta.CategoriaAdmin;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.CambioDeAtributoRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.CambioDeCategoriaRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.SolicitudDeAtributoRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.SolicitudDeCategoriaRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.seguridad.ActorDelToken;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeAtributo;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeCambioDeAtributo;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeCambioDeCategoria;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeCategoria;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarAtributos;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarCategorias;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarCategorias;
import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.valor.NodoDelArbol;

/**
 * Administración de categorías y atributos (docs/84 §5.3). Toda la ruta {@code /v1/admin/**} exige admin con el
 * segundo paso en la cadena de seguridad, y los casos de uso lo vuelven a exigir. No hay {@code DELETE}: una
 * categoría no se borra, se cierra (docs/05; docs/86 K13).
 */
@RestController
@RequestMapping("/v1/admin/categorias")
public class CategoriaAdminControlador {

    private final ConsultarCategorias consultar;
    private final AdministrarCategorias categorias;
    private final AdministrarAtributos atributos;
    private final ResolvedorDeIp resolvedorDeIp;

    public CategoriaAdminControlador(ConsultarCategorias consultar, AdministrarCategorias categorias,
            AdministrarAtributos atributos, ResolvedorDeIp resolvedorDeIp) {
        this.consultar = consultar;
        this.categorias = categorias;
        this.atributos = atributos;
        this.resolvedorDeIp = resolvedorDeIp;
    }

    @GetMapping
    public ArbolAdminRespuesta arbol(@AuthenticationPrincipal Jwt token, HttpServletRequest peticion) {
        return new ArbolAdminRespuesta(consultar.completo(contexto(token, peticion)).stream()
                .map(CategoriaAdminControlador::aRespuesta).toList());
    }

    @GetMapping("/{categoriaId}")
    public CategoriaAdmin una(@AuthenticationPrincipal Jwt token, @PathVariable UUID categoriaId,
            HttpServletRequest peticion) {
        return aRespuesta(consultar.una(contexto(token, peticion), categoriaId));
    }

    @PostMapping
    public ResponseEntity<CategoriaAdmin> crear(@AuthenticationPrincipal Jwt token,
            @RequestBody SolicitudDeCategoriaRest cuerpo, HttpServletRequest peticion) {
        Categoria creada = categorias.crear(contexto(token, peticion),
                new SolicitudDeCategoria(cuerpo.nombre(), cuerpo.padreId(), cuerpo.estadoApertura()));
        return ResponseEntity.status(HttpStatus.CREATED).body(aRespuesta(creada));
    }

    @PutMapping("/{categoriaId}")
    public CategoriaAdmin cambiar(@AuthenticationPrincipal Jwt token, @PathVariable UUID categoriaId,
            @RequestBody CambioDeCategoriaRest cuerpo, HttpServletRequest peticion) {
        return aRespuesta(categorias.cambiar(contexto(token, peticion), new SolicitudDeCambioDeCategoria(
                categoriaId, cuerpo.nombre(), cuerpo.estadoApertura(), cuerpo.version())));
    }

    @PostMapping("/{categoriaId}/atributos")
    public ResponseEntity<AtributoAdmin> agregarAtributo(@AuthenticationPrincipal Jwt token,
            @PathVariable UUID categoriaId, @RequestBody SolicitudDeAtributoRest cuerpo, HttpServletRequest peticion) {
        AtributoDeCategoria creado = atributos.agregar(contexto(token, peticion), new SolicitudDeAtributo(categoriaId,
                cuerpo.nombre(), cuerpo.nivel(), cuerpo.obligatorio(), cuerpo.visibleEnFiltro()));
        return ResponseEntity.status(HttpStatus.CREATED).body(aRespuesta(creado, false));
    }

    @PutMapping("/{categoriaId}/atributos/{atributoId}")
    public AtributoAdmin cambiarAtributo(@AuthenticationPrincipal Jwt token, @PathVariable UUID categoriaId,
            @PathVariable UUID atributoId, @RequestBody CambioDeAtributoRest cuerpo, HttpServletRequest peticion) {
        return aRespuesta(atributos.cambiar(contexto(token, peticion), new SolicitudDeCambioDeAtributo(categoriaId,
                atributoId, cuerpo.nombre(), cuerpo.obligatorio(), cuerpo.visibleEnFiltro(), cuerpo.version())), false);
    }

    private ContextoDeLlamada contexto(Jwt token, HttpServletRequest peticion) {
        return new ContextoDeLlamada(ActorDelToken.de(token), OrigenDeAuditoria.WEB,
                resolvedorDeIp.ipParaAuditoria(peticion), peticion.getHeader(HttpHeaders.USER_AGENT));
    }

    private static CategoriaAdmin aRespuesta(NodoDelArbol nodo) {
        List<AtributoAdmin> todos = new ArrayList<>();
        nodo.heredados().forEach(a -> todos.add(aRespuesta(a, true)));
        nodo.propios().forEach(a -> todos.add(aRespuesta(a, false)));
        return aRespuesta(nodo.categoria(), todos, nodo.hijas().stream().map(CategoriaAdminControlador::aRespuesta).toList());
    }

    private static CategoriaAdmin aRespuesta(Categoria c) {
        return aRespuesta(c, List.of(), List.of());
    }

    private static CategoriaAdmin aRespuesta(Categoria c, List<AtributoAdmin> atributos, List<CategoriaAdmin> hijas) {
        return new CategoriaAdmin(c.id().toString(), c.padreId() == null ? null : c.padreId().toString(),
                c.nombre().texto(), c.estado().name(), c.version(), c.creadoEn(), c.actualizadoEn(), atributos, hijas);
    }

    private static AtributoAdmin aRespuesta(AtributoDeCategoria a, boolean heredado) {
        return new AtributoAdmin(a.id().toString(), a.categoriaId().toString(), a.nombre().texto(), a.nivel().name(),
                a.obligatorio(), a.visibleEnFiltro(), a.version(), heredado);
    }
}
