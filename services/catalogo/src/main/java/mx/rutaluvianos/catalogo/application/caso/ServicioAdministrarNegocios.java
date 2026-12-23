package mx.rutaluvianos.catalogo.application.caso;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategoriasAutorizadas;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracion;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditados;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaDeAdministracionDeNegocio;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoEncontrada;
import mx.rutaluvianos.catalogo.domain.error.CategoriaYaAutorizada;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio.Llamada;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.modelo.CategoriaAutorizada;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAdministracion;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeCategoriaDeNegocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeNegocios;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.MotivoDeDecision;

/**
 * Las decisiones del admin sobre un negocio. Orden de cada una: (1) ser admin con el segundo paso, antes de abrir nada;
 * (2) dentro de la transacción (admin + ESE negocio activo): validar el motivo, leer el negocio, comprobar que no es del
 * propio admin (N23) y la versión; (3) dar el paso, que comprueba la máquina de estados (409); (4) la auditoría con el
 * antes y el después. Si la auditoría falla, la decisión se deshace. Un rechazo también deja rastro, con tope.
 */
public final class ServicioAdministrarNegocios implements AdministrarNegocios {

    static final String ACCION_APROBAR = "APROBAR_NEGOCIO";
    static final String ACCION_RECHAZAR = "RECHAZAR_NEGOCIO";
    static final String ACCION_SUSPENDER = "SUSPENDER_NEGOCIO";
    static final String ACCION_REACTIVAR = "REACTIVAR_NEGOCIO";
    static final String ACCION_AUTORIZAR_CATEGORIA = "AUTORIZAR_CATEGORIA_DE_NEGOCIO";

    private final OperacionAuditadaDeAdministracionDeNegocio operacionAuditada;
    private final TransaccionDeAdministracion administracion;
    private final RepositorioNegocios negocios;
    private final RepositorioCategorias categorias;
    private final RepositorioCategoriasAutorizadas autorizadas;
    private final GeneradorId ids;
    private final Reloj reloj;
    private final FiltroDeRechazosAuditados rechazos;
    private final int maximo;

    public ServicioAdministrarNegocios(OperacionAuditadaDeAdministracionDeNegocio operacionAuditada,
            TransaccionDeAdministracion administracion, RepositorioNegocios negocios, RepositorioCategorias categorias,
            RepositorioCategoriasAutorizadas autorizadas, GeneradorId ids, Reloj reloj, FiltroDeRechazosAuditados rechazos,
            int maximo) {
        this.operacionAuditada = Objects.requireNonNull(operacionAuditada);
        this.administracion = Objects.requireNonNull(administracion);
        this.negocios = Objects.requireNonNull(negocios);
        this.categorias = Objects.requireNonNull(categorias);
        this.autorizadas = Objects.requireNonNull(autorizadas);
        this.ids = Objects.requireNonNull(ids);
        this.reloj = Objects.requireNonNull(reloj);
        this.rechazos = Objects.requireNonNull(rechazos);
        if (maximo < 1) {
            throw new IllegalArgumentException("El maximo del listado debe ser al menos 1");
        }
        this.maximo = maximo;
    }

    @Override
    public List<Negocio> listar(ContextoDeLlamada contexto, EstadoDeNegocio estado) {
        PoliticaDeAdministracion.exigirAdmin(contexto.actor());
        return administracion.ejecutarComoAdmin(() -> negocios.listarParaAdmin(estado, maximo));
    }

    @Override
    public Negocio aprobar(ContextoDeLlamada contexto, UUID negocioId, Long version) {
        return decidir(contexto, negocioId, version, ACCION_APROBAR, false, null, (n, m, ahora) -> n.aprobar(ahora));
    }

    @Override
    public Negocio rechazar(ContextoDeLlamada contexto, UUID negocioId, String motivo, Long version) {
        return decidir(contexto, negocioId, version, ACCION_RECHAZAR, true, motivo, Negocio::rechazar);
    }

    @Override
    public Negocio suspender(ContextoDeLlamada contexto, UUID negocioId, String motivo, Long version) {
        return decidir(contexto, negocioId, version, ACCION_SUSPENDER, true, motivo, Negocio::suspender);
    }

    @Override
    public Negocio reactivar(ContextoDeLlamada contexto, UUID negocioId, Long version) {
        return decidir(contexto, negocioId, version, ACCION_REACTIVAR, false, null, (n, m, ahora) -> n.reactivar(ahora));
    }

    /** El paso de la máquina de estados que da una decisión; {@code motivo} es {@code null} si no lleva. */
    @FunctionalInterface
    private interface Paso {
        Negocio dar(Negocio negocio, MotivoDeDecision motivo, Instant ahora);
    }

    /**
     * @param pideMotivo si es {@code true}, el motivo se valida ANTES de leer el negocio: uno vacío es un 400 sin importar
     *                   en qué estado esté
     */
    private Negocio decidir(ContextoDeLlamada contexto, UUID negocioId, Long version, String accion, boolean pideMotivo,
            String motivoCrudo, Paso paso) {
        Negocio[] antes = new Negocio[1];
        return operacionAuditada.ejecutar(
                () -> PoliticaDeAdministracion.exigirAdmin(contexto.actor()),
                negocioId,
                () -> {
                    MotivoDeDecision motivo = pideMotivo ? MotivoDeDecision.de(motivoCrudo, "el motivo") : null;
                    Negocio actual = negocios.buscar(negocioId).orElseThrow(NegocioNoEncontrado::new);
                    PoliticaDeNegocios.exigirQueNoSeaSuyo(contexto.actor(), actual);
                    if (version != null && version != actual.version()) {
                        throw new VersionDesactualizada();
                    }
                    antes[0] = actual;
                    return negocios.guardarCambios(paso.dar(actual, motivo, reloj.ahora()));
                },
                guardado -> EventosDeNegocio.exito(accion, llamada(contexto), EventosDeNegocio.PERMISO_ADMIN, antes[0], guardado),
                rechazo -> rechazo(contexto, accion, EventosDeNegocio.ENTIDAD, negocioId, rechazo));
    }

    @Override
    public CategoriaAutorizada autorizarCategoria(ContextoDeLlamada contexto, UUID negocioId, UUID categoriaId,
            String evidencia) {
        return operacionAuditada.ejecutar(
                () -> PoliticaDeAdministracion.exigirAdmin(contexto.actor()),
                negocioId,
                () -> {
                    MotivoDeDecision laEvidencia = MotivoDeDecision.de(evidencia, "la evidencia");
                    Negocio negocio = negocios.buscar(negocioId).orElseThrow(NegocioNoEncontrado::new);
                    PoliticaDeNegocios.exigirQueNoSeaSuyo(contexto.actor(), negocio);
                    if (categoriaId == null) {
                        throw new CategoriaNoEncontrada();
                    }
                    Categoria categoria = categorias.buscar(categoriaId).orElseThrow(CategoriaNoEncontrada::new);
                    PoliticaDeCategoriaDeNegocio.exigirAutorizable(categoria);
                    if (autorizadas.existe(negocioId, categoriaId)) {
                        throw new CategoriaYaAutorizada();
                    }
                    CategoriaAutorizada nueva = new CategoriaAutorizada(ids.nuevo(), negocioId, categoriaId, laEvidencia,
                            contexto.actor().usuarioId(), reloj.ahora());
                    autorizadas.guardar(nueva);
                    return nueva;
                },
                guardada -> EventosDeNegocio.categoriaAutorizada(ACCION_AUTORIZAR_CATEGORIA, llamada(contexto), guardada),
                rechazo -> rechazo(contexto, ACCION_AUTORIZAR_CATEGORIA, EventosDeNegocio.ENTIDAD_CATEGORIA_AUTORIZADA,
                        negocioId, rechazo));
    }

    private Llamada llamada(ContextoDeLlamada contexto) {
        return new Llamada(contexto.actor().usuarioId(), contexto.origen(), contexto.ip(), contexto.userAgent(), reloj.ahora());
    }

    private EventoDeAuditoria rechazo(ContextoDeLlamada contexto, String accion, String entidad, UUID negocioId,
            ErrorDominio motivo) {
        if (!rechazos.anotar(contexto.actor().usuarioId(), "%s:%s".formatted(accion, negocioId),
                motivo.getClass().getSimpleName())) {
            return null;
        }
        return EventosDeNegocio.rechazo(accion, entidad, llamada(contexto), negocioId, motivo);
    }
}
