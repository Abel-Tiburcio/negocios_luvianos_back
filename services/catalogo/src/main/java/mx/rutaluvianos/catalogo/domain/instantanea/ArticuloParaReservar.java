package mx.rutaluvianos.catalogo.domain.instantanea;

import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.estado.EstadoProducto;

/**
 * Lo que hace falta saber de un artículo, YA BLOQUEADO, para decidir si se le puede apartar stock: de qué negocio y producto es,
 * en qué estado están y cuántas unidades hay y cuántas están apartadas. No lleva el costo ni el precio: nunca los necesita.
 * Lo disponible es {@code stock − stockReservado} (docs/84 R8).
 */
public record ArticuloParaReservar(UUID id, UUID negocioId, UUID productoId, EstadoDeNegocio estadoDelNegocio,
        EstadoProducto estadoDelProducto, int stock, int stockReservado) {

    public ArticuloParaReservar {
        Objects.requireNonNull(id, "El articulo es obligatorio");
        Objects.requireNonNull(negocioId, "El negocio es obligatorio");
        Objects.requireNonNull(productoId, "El producto es obligatorio");
        Objects.requireNonNull(estadoDelNegocio, "El estado del negocio es obligatorio");
        Objects.requireNonNull(estadoDelProducto, "El estado del producto es obligatorio");
    }

    /** Unidades que todavía se pueden apartar. */
    public int disponible() {
        return stock - stockReservado;
    }

    /** {@code true} solo si el negocio y el producto están {@code ACTIVO} (un negocio suspendido o un producto pausado no vende). */
    public boolean seVende() {
        return estadoDelNegocio == EstadoDeNegocio.ACTIVO && estadoDelProducto == EstadoProducto.ACTIVO;
    }
}
