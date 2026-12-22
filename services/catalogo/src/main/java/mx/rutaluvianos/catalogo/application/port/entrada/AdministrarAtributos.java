package mx.rutaluvianos.catalogo.application.port.entrada;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeAtributo;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeCambioDeAtributo;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;

/** Agregar y cambiar los atributos de una categoría (docs/86 K10, K11). No se borra nada. */
public interface AdministrarAtributos {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido nombre vacío, largo o con caracteres raros
     * @throws mx.rutaluvianos.catalogo.domain.error.CategoriaNoEncontrada     la categoría no existe
     * @throws mx.rutaluvianos.catalogo.domain.error.NombreRepetido            ya hay uno igual en esa categoría, en su padre o en sus hijas
     */
    AtributoDeCategoria agregar(ContextoDeLlamada contexto, SolicitudDeAtributo solicitud);

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.AtributoNoEncontrado si no existe en esa categoría
     * @throws mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada si otra persona lo cambió antes
     */
    AtributoDeCategoria cambiar(ContextoDeLlamada contexto, SolicitudDeCambioDeAtributo solicitud);
}
