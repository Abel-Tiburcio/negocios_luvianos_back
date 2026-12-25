package mx.rutaluvianos.catalogo.application.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Lo que un servicio de la plataforma puede saber de un artículo: precio vigente, moneda, nombre, unidad, a qué negocio y
 * producto pertenece, si se puede vender y cuántas unidades quedan disponibles ({@code stock − reservado}).
 * <strong>No tiene campo de costo</strong> (privado del dueño, decisión 221): ninguna ruta puede devolverlo por descuido.
 *
 * @param estado {@code ACTIVO} si el negocio y el producto están activos (se puede reservar); {@code NO_DISPONIBLE} si no
 */
public record ArticuloInterno(UUID id, UUID negocioId, UUID productoId, String nombre, BigDecimal precio, String moneda,
        String unidadVenta, String estado, String estadoDelProducto, String estadoDelNegocio, int disponible) {
}
