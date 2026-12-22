package mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo;

import java.time.temporal.ChronoUnit;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ProductoFila;
import mx.rutaluvianos.catalogo.domain.estado.EstadoProducto;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;

/** Traduce entre el producto del dominio y su fila. */
public class MapeadorProducto {

    public ProductoFila aFila(Producto producto) {
        ProductoFila fila = new ProductoFila();
        fila.setId(producto.id());
        fila.setNegocioId(producto.negocioId());
        fila.setNombre(producto.nombre());
        fila.setDescripcion(producto.descripcion());
        fila.setEstado(producto.estado().name());
        // La misma precisión que timestamptz, para que lo guardado y lo leído coincidan.
        fila.setCreadoEn(producto.creadoEn().truncatedTo(ChronoUnit.MICROS));
        return fila;
    }

    public Producto aDominio(ProductoFila fila) {
        return new Producto(fila.getId(), fila.getNegocioId(), fila.getNombre(), fila.getDescripcion(),
                EstadoProducto.valueOf(fila.getEstado()), fila.getCreadoEn());
    }
}
