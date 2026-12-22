package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;

/** Lista los productos <strong>propios</strong> de un negocio donde la persona tiene rol. */
public interface ListarProductosDelNegocio {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.SinPermiso si no tiene rol de lectura en ese negocio
     */
    List<Producto> ejecutar(ContextoDeLlamada contexto, UUID negocioId);
}
