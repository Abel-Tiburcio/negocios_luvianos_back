package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.ListadoDeProductos;

/**
 * Lista los productos <strong>propios</strong> de un negocio donde la persona tiene rol, con sus artículos y el contador del
 * plan («12 de 40»). Se resuelve en 3 consultas, sin importar cuántos productos haya. Nunca lleva el costo.
 */
public interface ListarProductosDelNegocio {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.SinPermiso si no tiene rol de lectura en ese negocio
     */
    ListadoDeProductos ejecutar(ContextoDeLlamada contexto, UUID negocioId);
}
