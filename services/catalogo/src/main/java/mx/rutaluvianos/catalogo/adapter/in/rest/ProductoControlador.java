package mx.rutaluvianos.catalogo.adapter.in.rest;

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

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.AjusteDeStockRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ArticuloRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.CambiosDeArticuloRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.CambiosDeProductoRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ProductoRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ProductosRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.SolicitudDeArticuloRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.SolicitudDeProductoRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ValorDeAtributoRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.VersionRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.seguridad.ActorDelToken;
import mx.rutaluvianos.catalogo.application.dto.AjusteDeStock;
import mx.rutaluvianos.catalogo.application.dto.CambiosDeArticulo;
import mx.rutaluvianos.catalogo.application.dto.CambiosDeProducto;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.DatosDeArticuloNuevo;
import mx.rutaluvianos.catalogo.application.dto.DatosDeProductoNuevo;
import mx.rutaluvianos.catalogo.application.dto.ValorDeAtributoSolicitado;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarArticulos;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarProductos;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarProducto;
import mx.rutaluvianos.catalogo.application.port.entrada.ListarProductosDelNegocio;
import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;

/**
 * Productos y artículos de un negocio (docs/84 §5.2). El negocio sale de la ruta y se contrasta con los roles <strong>del
 * token</strong>: sin rol en ese negocio es 403 con el mismo cuerpo exista o no el negocio. El estado, el negocio, la moneda y lo
 * reservado nunca se toman del cuerpo (un campo de más se ignora). Sin {@code DELETE}: nada se borra, se pausa. Ninguna respuesta
 * lleva el costo.
 */
@RestController
@RequestMapping("/v1/negocios/{negocioId}")
public class ProductoControlador {

    private final AdministrarProductos productos;
    private final AdministrarArticulos articulos;
    private final ListarProductosDelNegocio listar;
    private final ConsultarProducto consultar;
    private final ResolvedorDeIp resolvedorDeIp;

    public ProductoControlador(AdministrarProductos productos, AdministrarArticulos articulos,
            ListarProductosDelNegocio listar, ConsultarProducto consultar, ResolvedorDeIp resolvedorDeIp) {
        this.productos = productos;
        this.articulos = articulos;
        this.listar = listar;
        this.consultar = consultar;
        this.resolvedorDeIp = resolvedorDeIp;
    }

    @GetMapping("/productos")
    public ProductosRespuesta listar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            HttpServletRequest peticion) {
        return ProductosRespuesta.de(listar.ejecutar(contexto(token, peticion), negocioId));
    }

    @GetMapping("/productos/{productoId}")
    public ProductoRespuesta detalle(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @PathVariable UUID productoId, HttpServletRequest peticion) {
        return ProductoRespuesta.de(consultar.ejecutar(contexto(token, peticion), negocioId, productoId), true);
    }

    @PostMapping("/productos")
    public ResponseEntity<ProductoRespuesta> crear(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @RequestBody SolicitudDeProductoRest cuerpo, HttpServletRequest peticion) {
        var creado = productos.crear(contexto(token, peticion), negocioId, new DatosDeProductoNuevo(cuerpo.nombre(),
                cuerpo.descripcion(), cuerpo.categoriaId(), cuerpo.pesoKg(), cuerpo.altoCm(), cuerpo.anchoCm(),
                cuerpo.largoCm(), cuerpo.esFragil(), cuerpo.requiereRefrigeracion(), articulosNuevos(cuerpo.articulos()),
                valores(cuerpo.atributos())));
        return ResponseEntity.status(HttpStatus.CREATED).body(ProductoRespuesta.de(creado, true));
    }

    @PutMapping("/productos/{productoId}")
    public ProductoRespuesta editar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @PathVariable UUID productoId, @RequestBody CambiosDeProductoRest cuerpo, HttpServletRequest peticion) {
        return ProductoRespuesta.de(productos.editar(contexto(token, peticion), negocioId, productoId,
                new CambiosDeProducto(cuerpo.nombre(), cuerpo.descripcion(), cuerpo.categoriaId(), cuerpo.pesoKg(),
                        cuerpo.altoCm(), cuerpo.anchoCm(), cuerpo.largoCm(), cuerpo.esFragil(),
                        cuerpo.requiereRefrigeracion(), cuerpo.atributos() == null ? null : valores(cuerpo.atributos())),
                cuerpo.version()), true);
    }

    @PostMapping("/productos/{productoId}/publicar")
    public ProductoRespuesta publicar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @PathVariable UUID productoId, @RequestBody(required = false) VersionRest cuerpo, HttpServletRequest peticion) {
        return ProductoRespuesta.de(productos.publicar(contexto(token, peticion), negocioId, productoId, version(cuerpo)), true);
    }

    @PostMapping("/productos/{productoId}/pausar")
    public ProductoRespuesta pausar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @PathVariable UUID productoId, @RequestBody(required = false) VersionRest cuerpo, HttpServletRequest peticion) {
        return ProductoRespuesta.de(productos.pausar(contexto(token, peticion), negocioId, productoId, version(cuerpo)), true);
    }

    @PostMapping("/productos/{productoId}/reactivar")
    public ProductoRespuesta reactivar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @PathVariable UUID productoId, @RequestBody(required = false) VersionRest cuerpo, HttpServletRequest peticion) {
        return ProductoRespuesta.de(productos.reactivar(contexto(token, peticion), negocioId, productoId, version(cuerpo)), true);
    }

    @PostMapping("/productos/{productoId}/articulos")
    public ResponseEntity<ArticuloRespuesta> crearArticulo(@AuthenticationPrincipal Jwt token,
            @PathVariable UUID negocioId, @PathVariable UUID productoId, @RequestBody SolicitudDeArticuloRest cuerpo,
            HttpServletRequest peticion) {
        var creado = articulos.crear(contexto(token, peticion), negocioId, productoId, articuloNuevo(cuerpo));
        return ResponseEntity.status(HttpStatus.CREATED).body(ArticuloRespuesta.de(creado, null));
    }

    @PutMapping("/articulos/{articuloId}")
    public ArticuloRespuesta editarArticulo(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @PathVariable UUID articuloId, @RequestBody CambiosDeArticuloRest cuerpo, HttpServletRequest peticion) {
        return ArticuloRespuesta.de(articulos.editar(contexto(token, peticion), negocioId, articuloId,
                new CambiosDeArticulo(cuerpo.sku(), cuerpo.nombre(), cuerpo.precio(), cuerpo.costo(), cuerpo.unidadVenta(),
                        cuerpo.atributos() == null ? null : valores(cuerpo.atributos())),
                cuerpo.version()), null);
    }

    @PutMapping("/articulos/{articuloId}/stock")
    public ArticuloRespuesta ajustarStock(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @PathVariable UUID articuloId, @RequestBody AjusteDeStockRest cuerpo, HttpServletRequest peticion) {
        return ArticuloRespuesta.de(articulos.ajustarStock(contexto(token, peticion), negocioId, articuloId,
                new AjusteDeStock(cuerpo.stock(), cuerpo.motivo(), cuerpo.version())), null);
    }

    private static Long version(VersionRest cuerpo) {
        return cuerpo == null ? null : cuerpo.version();
    }

    private static List<DatosDeArticuloNuevo> articulosNuevos(List<SolicitudDeArticuloRest> cuerpo) {
        return cuerpo == null ? null : cuerpo.stream().map(ProductoControlador::articuloNuevo).toList();
    }

    private static DatosDeArticuloNuevo articuloNuevo(SolicitudDeArticuloRest a) {
        if (a == null) {
            return null;
        }
        return new DatosDeArticuloNuevo(a.sku(), a.nombre(), a.precio(), a.costo(), a.stock(), a.unidadVenta(),
                valores(a.atributos()));
    }

    private static List<ValorDeAtributoSolicitado> valores(List<ValorDeAtributoRest> cuerpo) {
        return cuerpo == null ? null : cuerpo.stream()
                .map(v -> v == null ? null : new ValorDeAtributoSolicitado(v.atributoId(), v.valor())).toList();
    }

    private ContextoDeLlamada contexto(Jwt token, HttpServletRequest peticion) {
        return new ContextoDeLlamada(ActorDelToken.de(token), OrigenDeAuditoria.WEB,
                resolvedorDeIp.ipParaAuditoria(peticion), peticion.getHeader(HttpHeaders.USER_AGENT));
    }
}
