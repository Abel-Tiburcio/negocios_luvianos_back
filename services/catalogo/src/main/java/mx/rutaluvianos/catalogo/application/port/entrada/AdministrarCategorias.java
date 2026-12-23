package mx.rutaluvianos.catalogo.application.port.entrada;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeCambioDeCategoria;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;

/**
 * Crear y cambiar categorías (docs/84 §5.3; docs/86 K4 a K9, K16). No se borra nada. Todo exige ser admin con el
 * segundo paso y deja rastro en la auditoría.
 */
public interface AdministrarCategorias {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido  nombre vacío, largo o con caracteres raros
     * @throws mx.rutaluvianos.catalogo.domain.error.CategoriaNoEncontrada      el padre no existe
     * @throws mx.rutaluvianos.catalogo.domain.error.CategoriaDemasiadoProfunda el padre ya es hijo de otra
     * @throws mx.rutaluvianos.catalogo.domain.error.NombreRepetido             ya existe bajo ese padre
     */
    Categoria crear(ContextoDeLlamada contexto, SolicitudDeCategoria solicitud);

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.CategoriaProhibidaNoCambia si es prohibida
     * @throws mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada       si otra persona la cambió antes
     * @throws mx.rutaluvianos.catalogo.domain.error.AperturaNoPermitida         si se quiere pasar a prohibida
     */
    Categoria cambiar(ContextoDeLlamada contexto, SolicitudDeCambioDeCategoria solicitud);
}
