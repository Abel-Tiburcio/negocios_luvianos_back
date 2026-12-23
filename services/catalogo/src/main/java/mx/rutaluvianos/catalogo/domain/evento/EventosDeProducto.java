package mx.rutaluvianos.catalogo.domain.evento;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio.Llamada;
import mx.rutaluvianos.catalogo.domain.modelo.Articulo;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.politica.SaneadorDeDatosAuditados;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.PermisoUsado;

/**
 * Cómo se anotan en la auditoría los hechos de productos, artículos y límites del plan (docs/84 R15; docs/88 P16, P20, P22):
 * una fila por cambio con el antes y el después. Los importes van como texto con 2 decimales (nunca coma flotante).
 *
 * <p><strong>El costo nunca va en claro:</strong> se anota {@code [OCULTO]} si el artículo tiene costo y nulo si no (así se
 * sabe que existe, pero no cuánto). Un rechazo anota solo la clase del motivo.</p>
 */
public final class EventosDeProducto {

    public static final String ENTIDAD_PRODUCTO = "producto";
    public static final String ENTIDAD_ARTICULO = "articulo";
    public static final String ENTIDAD_LIMITE = "limite_de_plan_negocio";

    private EventosDeProducto() {
    }

    /** Un producto nuevo con sus artículos. */
    public static EventoDeAuditoria productoCreado(String accion, Llamada llamada, String permisoRef, Producto producto,
            List<Articulo> articulos) {
        Map<String, Object> despues = datos(producto);
        despues.put("articulos", resumenes(articulos));
        return evento(accion, ENTIDAD_PRODUCTO, llamada, permisoRef, producto.id(), producto.negocioId(), null, despues);
    }

    /** Un cambio del producto (edición, publicar, pausar, reactivar): antes y después. */
    public static EventoDeAuditoria productoCambiado(String accion, Llamada llamada, String permisoRef, Producto antes,
            Producto despues) {
        return evento(accion, ENTIDAD_PRODUCTO, llamada, permisoRef, despues.id(), despues.negocioId(), datos(antes), datos(despues));
    }

    /**
     * Un artículo nuevo y el estado de su producto antes y después (el sistema lo mueve entre ACTIVO y AGOTADO por el stock).
     * Antes no hay artículo, así que solo se anota el estado del producto.
     */
    public static EventoDeAuditoria articuloCreado(String accion, Llamada llamada, String permisoRef, Articulo articulo,
            Producto productoAntes, Producto productoDespues) {
        Map<String, Object> antes = new LinkedHashMap<>();
        antes.put("estadoDelProducto", productoAntes.estado().name());
        Map<String, Object> despues = datos(articulo);
        despues.put("estadoDelProducto", productoDespues.estado().name());
        return evento(accion, ENTIDAD_ARTICULO, llamada, permisoRef, articulo.id(), articulo.negocioId(), antes, despues);
    }

    /** Un cambio del artículo (precio, costo, nombre...): el precio de antes y de después queda en el rastro. */
    public static EventoDeAuditoria articuloCambiado(String accion, Llamada llamada, String permisoRef, Articulo antes,
            Articulo despues) {
        return evento(accion, ENTIDAD_ARTICULO, llamada, permisoRef, despues.id(), despues.negocioId(), datos(antes), datos(despues));
    }

    /**
     * Un ajuste de stock: el stock y la versión de antes y de después, el motivo y, si el sistema movió el estado del producto
     * (ACTIVO ↔ AGOTADO), el estado de antes y de después. Lo reservado se anota pero este paso no lo toca.
     */
    public static EventoDeAuditoria stockAjustado(String accion, Llamada llamada, String permisoRef, Articulo antes,
            Articulo despues, String motivo, Producto productoAntes, Producto productoDespues) {
        Map<String, Object> datosAntes = new LinkedHashMap<>();
        datosAntes.put("stock", antes.stock());
        datosAntes.put("stockReservado", antes.stockReservado());
        datosAntes.put("version", antes.version());
        datosAntes.put("estadoDelProducto", productoAntes.estado().name());
        Map<String, Object> datosDespues = new LinkedHashMap<>();
        datosDespues.put("stock", despues.stock());
        datosDespues.put("stockReservado", despues.stockReservado());
        datosDespues.put("version", despues.version());
        datosDespues.put("estadoDelProducto", productoDespues.estado().name());
        datosDespues.put("motivo", motivo);
        return evento(accion, ENTIDAD_ARTICULO, llamada, permisoRef, despues.id(), despues.negocioId(), datosAntes, datosDespues);
    }

    /** Los límites del plan de un negocio: antes ({@code null} si no había) y después. */
    public static EventoDeAuditoria limitesFijados(String accion, Llamada llamada, String permisoRef, LimiteDePlan antes,
            LimiteDePlan despues) {
        return evento(accion, ENTIDAD_LIMITE, llamada, permisoRef, despues.negocioId(), despues.negocioId(),
                antes == null ? null : datos(antes), datos(despues));
    }

    public static Map<String, Object> datos(Producto producto) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("nombre", producto.nombre());
        datos.put("descripcion", producto.descripcion());
        datos.put("estado", producto.estado().name());
        datos.put("categoriaId", texto(producto.categoriaId()));
        datos.put("pesoKg", producto.pesoKg() == null ? null : producto.pesoKg().toPlainString());
        datos.put("altoCm", producto.altoCm() == null ? null : producto.altoCm().toPlainString());
        datos.put("anchoCm", producto.anchoCm() == null ? null : producto.anchoCm().toPlainString());
        datos.put("largoCm", producto.largoCm() == null ? null : producto.largoCm().toPlainString());
        datos.put("esFragil", producto.esFragil());
        datos.put("requiereRefrigeracion", producto.requiereRefrigeracion());
        datos.put("version", producto.version());
        return datos;
    }

    public static Map<String, Object> datos(Articulo articulo) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("productoId", texto(articulo.productoId()));
        datos.put("sku", articulo.sku());
        datos.put("nombre", articulo.nombre());
        datos.put("precio", articulo.precio().importe().toPlainString());
        datos.put("costo", articulo.costo() == null ? null : SaneadorDeDatosAuditados.OCULTO);
        datos.put("moneda", articulo.moneda());
        datos.put("stock", articulo.stock());
        datos.put("stockReservado", articulo.stockReservado());
        datos.put("unidadVenta", articulo.unidadVenta());
        datos.put("version", articulo.version());
        return datos;
    }

    public static Map<String, Object> datos(LimiteDePlan limite) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("maxProductos", limite.maxProductos());
        datos.put("maxUnidades", limite.maxUnidades());
        datos.put("maxFotos", limite.maxFotos());
        datos.put("maxZonas", limite.maxZonas());
        datos.put("version", limite.version());
        return datos;
    }

    private static List<Object> resumenes(List<Articulo> articulos) {
        List<Object> lista = new ArrayList<>();
        for (Articulo articulo : articulos) {
            lista.add(datos(articulo));
        }
        return lista;
    }

    private static EventoDeAuditoria evento(String accion, String entidad, Llamada llamada, String permisoRef, UUID entidadId,
            UUID negocioId, Map<String, Object> antes, Map<String, Object> despues) {
        return EventoDeAuditoria.nuevo(accion, entidad, ResultadoDeAuditoria.OK, llamada.origen(), llamada.ahora())
                .porUsuario(llamada.usuario())
                .sobre(entidadId)
                .delNegocio(negocioId)
                .conPermiso(new PermisoUsado(EventosDeNegocio.TIPO_DE_PERMISO, permisoRef))
                .desde(llamada.ip(), llamada.userAgent())
                .conDatos(antes, despues);
    }

    private static String texto(UUID id) {
        return id == null ? null : id.toString();
    }
}
