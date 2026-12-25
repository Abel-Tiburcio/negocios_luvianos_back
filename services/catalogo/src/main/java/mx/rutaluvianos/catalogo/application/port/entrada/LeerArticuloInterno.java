package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ArticuloInterno;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeServicio;

/** Lo que un servicio necesita saber de un artículo para cotizar y reservar (docs/94 RV20). Nunca el costo. */
public interface LeerArticuloInterno {

    /** @throws mx.rutaluvianos.catalogo.domain.error.ArticuloNoEncontrado si no existe (404) */
    ArticuloInterno ejecutar(ContextoDeServicio contexto, UUID articuloId);
}
