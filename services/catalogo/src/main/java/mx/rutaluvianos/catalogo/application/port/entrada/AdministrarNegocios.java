package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.CategoriaAutorizada;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;

/**
 * Lo que el admin hace con los negocios (docs/84 §5.3; docs/87 N11 a N20, N23). Todo exige admin con segundo paso, nunca
 * sobre un negocio propio, y deja rastro en la auditoría. {@code version} es opcional: si se manda, debe ser la vigente.
 */
public interface AdministrarNegocios {

    /** Las solicitudes y los negocios, más nuevos primero, hasta el tope configurado; {@code estado} {@code null} = todos. */
    List<Negocio> listar(ContextoDeLlamada contexto, EstadoDeNegocio estado);

    /** {@code EN_REVISION → ACTIVO}. */
    Negocio aprobar(ContextoDeLlamada contexto, UUID negocioId, Long version);

    /** {@code EN_REVISION → BORRADOR}, con motivo obligatorio. */
    Negocio rechazar(ContextoDeLlamada contexto, UUID negocioId, String motivo, Long version);

    /** {@code ACTIVO → SUSPENDIDO}, con motivo obligatorio. */
    Negocio suspender(ContextoDeLlamada contexto, UUID negocioId, String motivo, Long version);

    /** {@code SUSPENDIDO → ACTIVO}. */
    Negocio reactivar(ContextoDeLlamada contexto, UUID negocioId, Long version);

    /**
     * Activa una categoría CERRADA para un negocio, con su evidencia.
     *
     * @throws mx.rutaluvianos.catalogo.domain.error.CategoriaNoAutorizable abierta o prohibida (409)
     * @throws mx.rutaluvianos.catalogo.domain.error.CategoriaYaAutorizada   ya estaba autorizada (409)
     */
    CategoriaAutorizada autorizarCategoria(ContextoDeLlamada contexto, UUID negocioId, UUID categoriaId, String evidencia);
}
