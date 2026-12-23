package mx.rutaluvianos.catalogo.application.caso;

import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.DatosDeNegocio;
import mx.rutaluvianos.catalogo.application.port.entrada.EditarNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategoriasAutorizadas;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditados;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditada;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio.Llamada;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeCategoriaDeNegocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeNegocios;
import mx.rutaluvianos.catalogo.domain.valor.CambiosDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;

/**
 * Edita un negocio. Orden: (1) cuenta activa, antes de abrir nada; (2) ya dentro de la transacción del negocio, <strong>quién
 * es la persona dueña antes que cualquier otra cosa</strong> (quien no lo es recibe el mismo 403 exista o no el negocio, y
 * no se entera de si el cuerpo era válido ni de en qué estado está); (3) versión, validación del cuerpo, categoría y paso de
 * estado; (4) la auditoría con el antes y el después. Un {@code ACTIVO} que cambia domicilio o categoría vuelve a revisión.
 */
public final class ServicioEditarNegocio implements EditarNegocio {

    static final String ACCION = "EDITAR_NEGOCIO";
    static final String ACCION_A_REVISION = "DEVOLVER_NEGOCIO_A_REVISION";

    private final OperacionAuditada operacionAuditada;
    private final RepositorioNegocios negocios;
    private final RepositorioCategorias categorias;
    private final RepositorioCategoriasAutorizadas autorizadas;
    private final GeneradorId ids;
    private final Reloj reloj;
    private final FiltroDeRechazosAuditados rechazos;

    public ServicioEditarNegocio(OperacionAuditada operacionAuditada, RepositorioNegocios negocios,
            RepositorioCategorias categorias, RepositorioCategoriasAutorizadas autorizadas, GeneradorId ids, Reloj reloj,
            FiltroDeRechazosAuditados rechazos) {
        this.operacionAuditada = Objects.requireNonNull(operacionAuditada);
        this.negocios = Objects.requireNonNull(negocios);
        this.categorias = Objects.requireNonNull(categorias);
        this.autorizadas = Objects.requireNonNull(autorizadas);
        this.ids = Objects.requireNonNull(ids);
        this.reloj = Objects.requireNonNull(reloj);
        this.rechazos = Objects.requireNonNull(rechazos);
    }

    @Override
    public Negocio ejecutar(ContextoDeLlamada contexto, UUID negocioId, DatosDeNegocio datos, Long versionEsperada) {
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
                    if (versionEsperada != null && versionEsperada != actual.version()) {
                        throw new VersionDesactualizada();
                    }
                    CambiosDeNegocio cambios = datos.aCambios();
                    Negocio editado = actual.editar(cambios, ids.nuevo(), reloj.ahora());
                    if (cambios.categoriaPrincipalId() != null
                            && !cambios.categoriaPrincipalId().equals(actual.categoriaPrincipalId())) {
                        PoliticaDeCategoriaDeNegocio.exigirElegible(cambios.categoriaPrincipalId(), categorias::buscar,
                                autorizadas.idsDe(negocioId));
                    }
                    return negocios.guardarCambios(editado);
                },
                guardado -> EventosDeNegocio.exito(
                        guardado.estado() != antes[0].estado() && guardado.estado() == EstadoDeNegocio.EN_REVISION
                                ? ACCION_A_REVISION : ACCION,
                        llamada(contexto), permiso[0], antes[0], guardado),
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
