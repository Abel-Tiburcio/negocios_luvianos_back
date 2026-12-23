package mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ArticuloFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.LimiteDePlanFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ProductoFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ValorAtributoFila;
import mx.rutaluvianos.catalogo.domain.estado.EstadoProducto;
import mx.rutaluvianos.catalogo.domain.modelo.Articulo;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.modelo.ValorDeAtributo;
import mx.rutaluvianos.catalogo.domain.valor.Dinero;

/**
 * Traduce entre productos, artículos, valores y límites del dominio y sus filas. Lo que sale de la base ya pasó por sus CHECK: se
 * reconstruye sin revalidar. Una fila nueva lleva la versión en {@code null}: con id asignado y versión puesta, Hibernate cree que
 * ya existe.
 */
public class MapeadorProducto {

    public ProductoFila aFilaNueva(Producto producto) {
        ProductoFila fila = new ProductoFila();
        fila.setId(producto.id());
        fila.setNegocioId(producto.negocioId());
        fila.setCreadoEn(micros(producto.creadoEn()));
        copiarCambiable(producto, fila);
        return fila;
    }

    public void copiarCambiable(Producto producto, ProductoFila fila) {
        fila.setCategoriaId(producto.categoriaId());
        fila.setNombre(producto.nombre());
        fila.setDescripcion(producto.descripcion());
        fila.setPesoKg(producto.pesoKg());
        fila.setAltoCm(producto.altoCm());
        fila.setAnchoCm(producto.anchoCm());
        fila.setLargoCm(producto.largoCm());
        fila.setEsFragil(producto.esFragil());
        fila.setRequiereRefrigeracion(producto.requiereRefrigeracion());
        fila.setEstado(producto.estado().name());
        fila.setActualizadoEn(micros(producto.actualizadoEn()));
    }

    public Producto aDominio(ProductoFila fila) {
        return new Producto(fila.getId(), fila.getNegocioId(), fila.getCategoriaId(), fila.getNombre(), fila.getDescripcion(),
                fila.getPesoKg(), fila.getAltoCm(), fila.getAnchoCm(), fila.getLargoCm(), fila.isEsFragil(),
                fila.isRequiereRefrigeracion(), EstadoProducto.valueOf(fila.getEstado()), fila.getVersion(),
                fila.getCreadoEn(), fila.getActualizadoEn());
    }

    public ArticuloFila aFilaNueva(Articulo articulo) {
        ArticuloFila fila = new ArticuloFila();
        fila.setId(articulo.id());
        fila.setNegocioId(articulo.negocioId());
        fila.setProductoId(articulo.productoId());
        fila.setCreadoEn(micros(articulo.creadoEn()));
        copiarCambiable(articulo, fila);
        return fila;
    }

    public void copiarCambiable(Articulo articulo, ArticuloFila fila) {
        fila.setSku(articulo.sku());
        fila.setSkuClave(articulo.claveDeSku());
        fila.setNombreArticulo(articulo.nombre());
        fila.setPrecioLista(articulo.precio().importe());
        fila.setCosto(articulo.costo() == null ? null : articulo.costo().importe());
        fila.setMoneda(articulo.moneda());
        fila.setStock(articulo.stock());
        fila.setUnidadVenta(articulo.unidadVenta());
        fila.setActualizadoEn(micros(articulo.actualizadoEn()));
    }

    public Articulo aDominio(ArticuloFila fila) {
        return new Articulo(fila.getId(), fila.getNegocioId(), fila.getProductoId(), fila.getSku(), fila.getNombreArticulo(),
                new Dinero(fila.getPrecioLista()), fila.getCosto() == null ? null : new Dinero(fila.getCosto()),
                fila.getMoneda(), fila.getStock(), fila.getStockReservado(), fila.getUnidadVenta(), fila.getVersion(),
                fila.getCreadoEn(), fila.getActualizadoEn());
    }

    public ValorDeAtributo aDominio(ValorAtributoFila fila) {
        return new ValorDeAtributo(fila.getId(), fila.getAtributoId(), fila.getValor());
    }

    public LimiteDePlanFila aFilaNueva(LimiteDePlan limite) {
        LimiteDePlanFila fila = new LimiteDePlanFila();
        fila.setNegocioId(limite.negocioId());
        fila.setCreadoEn(micros(limite.creadoEn()));
        copiarCambiable(limite, fila);
        return fila;
    }

    public void copiarCambiable(LimiteDePlan limite, LimiteDePlanFila fila) {
        fila.setMaxProductos(limite.maxProductos());
        fila.setMaxUnidades(limite.maxUnidades());
        fila.setMaxFotos(limite.maxFotos());
        fila.setMaxZonas(limite.maxZonas());
        fila.setActualizadoEn(micros(limite.actualizadoEn()));
    }

    public LimiteDePlan aDominio(LimiteDePlanFila fila) {
        return new LimiteDePlan(fila.getNegocioId(), fila.getMaxProductos(), fila.getMaxUnidades(), fila.getMaxFotos(),
                fila.getMaxZonas(), fila.getVersion(), fila.getCreadoEn(), fila.getActualizadoEn());
    }

    private static Instant micros(Instant instante) {
        return instante.truncatedTo(ChronoUnit.MICROS);
    }
}
