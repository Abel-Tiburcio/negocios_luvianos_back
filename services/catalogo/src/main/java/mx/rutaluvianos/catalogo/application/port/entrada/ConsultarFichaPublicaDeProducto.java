package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.FichaPublicaDeProducto;

/**
 * La ficha pública de un producto (docs/84 §5.1; docs/90 F18): sin sesión. Un producto que no existe, que no está {@code ACTIVO} o
 * cuyo negocio no está {@code ACTIVO} da el MISMO 404. Nunca lleva el costo.
 */
public interface ConsultarFichaPublicaDeProducto {

    FichaPublicaDeProducto ejecutar(UUID productoId);
}
