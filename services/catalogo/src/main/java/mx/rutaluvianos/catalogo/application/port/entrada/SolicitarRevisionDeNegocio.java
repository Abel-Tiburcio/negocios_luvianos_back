package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;

/** Pedir la revisión: {@code BORRADOR → EN_REVISION} (docs/84 §5.2; docs/87 N7, N10). */
public interface SolicitarRevisionDeNegocio {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.DatosDeNegocioIncompletos     falta algo (400, dice qué)
     * @throws mx.rutaluvianos.catalogo.domain.error.TransicionDeNegocioInvalida   no está en BORRADOR (409)
     * @throws mx.rutaluvianos.catalogo.domain.error.CategoriaNoPermitida          la categoría ya no se puede elegir (403)
     */
    Negocio ejecutar(ContextoDeLlamada contexto, UUID negocioId);
}
