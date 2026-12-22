package mx.rutaluvianos.catalogo.adapter.in.rest;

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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ProductoRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ProductosRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.SolicitudDeProductoRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.seguridad.ActorDelToken;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeProductoBorrador;
import mx.rutaluvianos.catalogo.application.port.entrada.CrearProductoBorrador;
import mx.rutaluvianos.catalogo.application.port.entrada.ListarProductosDelNegocio;
import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;

/**
 * Endpoint mínimo para demostrar el aislamiento entre negocios (docs/84 C23 y C24, paso 1):
 * crear un producto en borrador y listar los propios.
 *
 * <p>El negocio sale de la ruta y se contrasta con los roles <strong>del token</strong>: sin rol en ese
 * negocio es 403 con el mismo cuerpo exista o no el negocio. El resto lo hace la base (RLS).</p>
 */
@RestController
@RequestMapping("/v1/negocios/{negocioId}/productos")
public class ProductoControlador {

    private final CrearProductoBorrador crear;
    private final ListarProductosDelNegocio listar;
    private final ResolvedorDeIp resolvedorDeIp;

    public ProductoControlador(CrearProductoBorrador crear, ListarProductosDelNegocio listar,
            ResolvedorDeIp resolvedorDeIp) {
        this.crear = crear;
        this.listar = listar;
        this.resolvedorDeIp = resolvedorDeIp;
    }

    @PostMapping
    public ResponseEntity<ProductoRespuesta> crear(@AuthenticationPrincipal Jwt token,
            @PathVariable UUID negocioId, @RequestBody SolicitudDeProductoRest cuerpo,
            HttpServletRequest peticion) {
        Producto producto = crear.ejecutar(contexto(token, peticion),
                new SolicitudDeProductoBorrador(negocioId, cuerpo.nombre(), cuerpo.descripcion()));
        return ResponseEntity.status(HttpStatus.CREATED).body(aRespuesta(producto));
    }

    @GetMapping
    public ProductosRespuesta listar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            HttpServletRequest peticion) {
        return new ProductosRespuesta(listar.ejecutar(contexto(token, peticion), negocioId).stream()
                .map(ProductoControlador::aRespuesta)
                .toList());
    }

    private ContextoDeLlamada contexto(Jwt token, HttpServletRequest peticion) {
        return new ContextoDeLlamada(ActorDelToken.de(token), OrigenDeAuditoria.WEB,
                resolvedorDeIp.ipParaAuditoria(peticion), peticion.getHeader(HttpHeaders.USER_AGENT));
    }

    private static ProductoRespuesta aRespuesta(Producto producto) {
        return new ProductoRespuesta(producto.id(), producto.negocioId(), producto.nombre(),
                producto.descripcion(), producto.estado().name(), producto.creadoEn());
    }
}
