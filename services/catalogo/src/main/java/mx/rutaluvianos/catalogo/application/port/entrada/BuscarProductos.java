package mx.rutaluvianos.catalogo.application.port.entrada;

import mx.rutaluvianos.catalogo.application.dto.PaginaDeProductos;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeBusqueda;

/**
 * La búsqueda pública de productos (docs/84 §5.1; docs/93): sin sesión y sin que el resultado dependa de quién pregunta. Solo salen
 * productos {@code ACTIVO} con unidades disponibles, de negocios {@code ACTIVO}.
 */
public interface BuscarProductos {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida un parámetro no cumple (texto fijo, sin eco)
     * @throws mx.rutaluvianos.catalogo.application.soporte.BusquedaNoDisponible la base falló (texto fijo, sin SQL)
     */
    PaginaDeProductos ejecutar(SolicitudDeBusqueda solicitud);
}
