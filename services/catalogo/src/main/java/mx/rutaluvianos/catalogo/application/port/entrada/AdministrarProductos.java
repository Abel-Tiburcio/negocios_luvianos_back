package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.CambiosDeProducto;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.DatosDeProductoNuevo;
import mx.rutaluvianos.catalogo.application.dto.ProductoConArticulos;

/**
 * Lo que el dueño o el encargado hacen con los productos de su negocio (docs/84 §5.2; docs/88 P1 a P10, P12, P13, P19, P21,
 * P24, P25, P29). Nada se borra: no hay {@code eliminar}; «borrar» es {@link #pausar}. Cada operación comprueba el rol EN ESE
 * negocio antes de tocar nada y deja su rastro en la auditoría (con rechazos incluidos, con tope). {@code version} es
 * opcional: si se manda, debe ser la vigente.
 *
 * <p>Errores: {@code SinPermiso} (403, igual exista o no el negocio), {@code NegocioNoEncontrado} / {@code ProductoNoEncontrado}
 * (404, solo para quien tiene rol), {@code NegocioNoActivo}, {@code PlanNoConfigurado}, {@code LimiteDePlanExcedido},
 * {@code TransicionDeProductoInvalida}, {@code VersionDesactualizada}, {@code SkuRepetido} (409), y los 400 de datos.</p>
 */
public interface AdministrarProductos {

    /** Crea un producto en {@code BORRADOR} con 0 o más artículos. El negocio debe estar {@code ACTIVO} y el plan configurado. */
    ProductoConArticulos crear(ContextoDeLlamada contexto, UUID negocioId, DatosDeProductoNuevo datos);

    /** Cambia lo que se manda (el estado no se cambia por aquí). */
    ProductoConArticulos editar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, CambiosDeProducto cambios,
            Long version);

    /** {@code BORRADOR → ACTIVO}, si tiene peso, medidas, categoría, atributos obligatorios y un artículo con precio y stock. */
    ProductoConArticulos publicar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, Long version);

    /** {@code ACTIVO} o {@code AGOTADO} → {@code PAUSADO}: conserva todo. */
    ProductoConArticulos pausar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, Long version);

    /** {@code PAUSADO → ACTIVO} (o {@code AGOTADO} si ya no queda stock: lo decide el sistema). */
    ProductoConArticulos reactivar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, Long version);
}
