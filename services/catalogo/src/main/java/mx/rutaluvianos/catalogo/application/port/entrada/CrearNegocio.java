package mx.rutaluvianos.catalogo.application.port.entrada;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.DatosDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;

/** Crear un negocio en {@code BORRADOR} (docs/84 §5.2; docs/87 N1 a N4, N8, N9). */
public interface CrearNegocio {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.CuentaNoVerificada     la cuenta no está activa (403)
     * @throws mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido nombre vacío, largo o con caracteres raros
     * @throws mx.rutaluvianos.catalogo.domain.error.CategoriaNoPermitida   categoría cerrada sin autorización o prohibida (403)
     */
    Negocio ejecutar(ContextoDeLlamada contexto, DatosDeNegocio datos);
}
