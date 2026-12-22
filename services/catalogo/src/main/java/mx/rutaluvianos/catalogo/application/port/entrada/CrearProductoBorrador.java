package mx.rutaluvianos.catalogo.application.port.entrada;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeProductoBorrador;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;

/** Crea un producto en {@code BORRADOR} en un negocio donde la persona es dueño o encargado. */
public interface CrearProductoBorrador {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.SinPermiso          si no tiene rol de escritura en ese negocio
     * @throws mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado si tiene rol pero el negocio no existe
     * @throws mx.rutaluvianos.catalogo.domain.error.NombreDeProductoInvalido si el nombre no sirve
     */
    Producto ejecutar(ContextoDeLlamada contexto, SolicitudDeProductoBorrador solicitud);
}
