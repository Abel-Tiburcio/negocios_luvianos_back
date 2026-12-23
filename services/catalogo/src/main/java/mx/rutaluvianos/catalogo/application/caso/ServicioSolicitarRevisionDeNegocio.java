package mx.rutaluvianos.catalogo.application.caso;

import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.port.entrada.SolicitarRevisionDeNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategoriasAutorizadas;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditados;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditada;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio.Llamada;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeCategoriaDeNegocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeNegocios;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;

/**
 * Pide la revisión: {@code BORRADOR → EN_REVISION}. Cuenta activa, luego persona dueña (antes que cualquier otra cosa),
 * luego el paso (409) y lo que falta (400), y por último que la categoría SIGA siendo elegible (el admin pudo cerrarla
 * después de que el dueño la eligió).
 */
public final class ServicioSolicitarRevisionDeNegocio implements SolicitarRevisionDeNegocio {

    static final String ACCION = "SOLICITAR_REVISION_DE_NEGOCIO";

    private final OperacionAuditada operacionAuditada;
    private final RepositorioNegocios negocios;
    private final RepositorioCategorias categorias;
    private final RepositorioCategoriasAutorizadas autorizadas;
    private final Reloj reloj;
    private final FiltroDeRechazosAuditados rechazos;

    public ServicioSolicitarRevisionDeNegocio(OperacionAuditada operacionAuditada, RepositorioNegocios negocios,
            RepositorioCategorias categorias, RepositorioCategoriasAutorizadas autorizadas, Reloj reloj,
            FiltroDeRechazosAuditados rechazos) {
        this.operacionAuditada = Objects.requireNonNull(operacionAuditada);
        this.negocios = Objects.requireNonNull(negocios);
        this.categorias = Objects.requireNonNull(categorias);
        this.autorizadas = Objects.requireNonNull(autorizadas);
        this.reloj = Objects.requireNonNull(reloj);
        this.rechazos = Objects.requireNonNull(rechazos);
    }

    @Override
    public Negocio ejecutar(ContextoDeLlamada contexto, UUID negocioId) {
        Negocio[] antes = new Negocio[1];
        String[] permiso = new String[1];
        return operacionAuditada.ejecutar(
                () -> PoliticaDeNegocios.exigirCuentaActiva(contexto.actor()),
                negocioId,
                () -> {
                    Negocio actual = negocios.buscar(negocioId)
                            .orElseThrow(() -> PoliticaDeNegocios.ausente(contexto.actor(), negocioId));
                    permiso[0] = PoliticaDeNegocios.exigirDueno(contexto.actor(), actual);
                    antes[0] = actual;
                    Negocio pedido = actual.solicitarRevision(reloj.ahora());
                    PoliticaDeCategoriaDeNegocio.exigirElegible(pedido.categoriaPrincipalId(), categorias::buscar,
                            autorizadas.idsDe(negocioId));
                    return negocios.guardarCambios(pedido);
                },
                guardado -> EventosDeNegocio.exito(ACCION, llamada(contexto), permiso[0], antes[0], guardado),
                rechazo -> rechazo(contexto, negocioId, rechazo));
    }

    private Llamada llamada(ContextoDeLlamada contexto) {
        return new Llamada(contexto.actor().usuarioId(), contexto.origen(), contexto.ip(), contexto.userAgent(), reloj.ahora());
    }

    private EventoDeAuditoria rechazo(ContextoDeLlamada contexto, UUID negocioId, ErrorDominio motivo) {
        if (!rechazos.anotar(contexto.actor().usuarioId(), "%s:%s".formatted(ACCION, negocioId),
                motivo.getClass().getSimpleName())) {
            return null;
        }
        return EventosDeNegocio.rechazo(ACCION, EventosDeNegocio.ENTIDAD, llamada(contexto), negocioId, motivo);
    }
}
