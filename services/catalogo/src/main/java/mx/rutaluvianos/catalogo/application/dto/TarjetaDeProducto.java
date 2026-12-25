package mx.rutaluvianos.catalogo.application.dto;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/**
 * La tarjeta de un producto en la búsqueda pública (docs/93 B1 y B5). El tipo no tiene campo de costo, de stock, de SKU, de
 * teléfono, de dueño ni de ruta original: ninguna capa puede devolverlos por descuido.
 *
 * @param precioDesde el precio más bajo entre los artículos con unidades disponibles
 * @param disponible  si hay algún artículo con unidades disponibles
 * @param foto        la foto principal, o {@code null} si el producto aún no tiene
 */
public record TarjetaDeProducto(UUID id, String nombre, UUID categoriaId, BigDecimal precioDesde, String moneda, boolean disponible,
        UUID negocioId, String negocioNombre, Foto foto) {

    /** Las dos rutas relativas que usa una tarjeta (nunca el original). */
    public record Foto(String ruta200, String ruta600) {

        public Foto {
            Objects.requireNonNull(ruta200, "La ruta de 200 es obligatoria");
            Objects.requireNonNull(ruta600, "La ruta de 600 es obligatoria");
        }
    }

    public TarjetaDeProducto {
        Objects.requireNonNull(id, "El producto es obligatorio");
        Objects.requireNonNull(nombre, "El nombre es obligatorio");
        Objects.requireNonNull(precioDesde, "El precio es obligatorio");
        Objects.requireNonNull(moneda, "La moneda es obligatoria");
        Objects.requireNonNull(negocioId, "El negocio es obligatorio");
        Objects.requireNonNull(negocioNombre, "El nombre del negocio es obligatorio");
    }
}
