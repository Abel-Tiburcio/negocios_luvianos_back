package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.FichaPublicaDeNegocio;

/** La ficha pública de un negocio aprobado (docs/84 §5.1; docs/87 N21). Sin sesión. */
public interface ConsultarFichaDeNegocio {

    /** @throws mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado no existe o no está ACTIVO: el mismo 404 */
    FichaPublicaDeNegocio ejecutar(UUID negocioId);
}
