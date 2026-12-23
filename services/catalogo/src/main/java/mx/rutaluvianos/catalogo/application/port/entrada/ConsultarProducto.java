package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.ProductoConArticulos;

/** Un producto del negocio con sus artículos y los valores de sus atributos. Nunca lleva el costo. */
public interface ConsultarProducto {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.SinPermiso          si no tiene rol de lectura en ese negocio
     * @throws mx.rutaluvianos.catalogo.domain.error.ProductoNoEncontrado si no existe en ese negocio
     */
    ProductoConArticulos ejecutar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId);
}
