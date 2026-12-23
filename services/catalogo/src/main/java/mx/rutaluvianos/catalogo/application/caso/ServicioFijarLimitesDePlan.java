package mx.rutaluvianos.catalogo.application.caso;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeLimitesDePlan;
import mx.rutaluvianos.catalogo.application.port.entrada.FijarLimitesDePlan;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioLimitesDePlan;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditados;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaDeAdministracionDeNegocio;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio.Llamada;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeProducto;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAdministracion;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeNegocios;
import mx.rutaluvianos.catalogo.domain.valor.Cantidad;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;

/**
 * El admin fija los límites del plan de un negocio. Orden: (1) admin con segundo paso, antes de abrir nada; (2) dentro de la
 * transacción (admin + ESE negocio activo): el negocio existe, no es del propio admin (la persona dueña no cambia su propio
 * límite) y la versión; (3) los valores (enteros de 0 o más, o nulo = sin límite); (4) la auditoría con el antes y el después.
 * Si la auditoría falla, el cambio se deshace. Un rechazo también deja rastro, con tope. Ningún valor está en el código.
 */
public final class ServicioFijarLimitesDePlan implements FijarLimitesDePlan {

    static final String ACCION = "FIJAR_LIMITES_DE_PLAN";

    private final OperacionAuditadaDeAdministracionDeNegocio operacionAuditada;
    private final RepositorioNegocios negocios;
    private final RepositorioLimitesDePlan limites;
    private final Reloj reloj;
    private final FiltroDeRechazosAuditados rechazos;

    public ServicioFijarLimitesDePlan(OperacionAuditadaDeAdministracionDeNegocio operacionAuditada,
            RepositorioNegocios negocios, RepositorioLimitesDePlan limites, Reloj reloj, FiltroDeRechazosAuditados rechazos) {
        this.operacionAuditada = Objects.requireNonNull(operacionAuditada);
        this.negocios = Objects.requireNonNull(negocios);
        this.limites = Objects.requireNonNull(limites);
        this.reloj = Objects.requireNonNull(reloj);
        this.rechazos = Objects.requireNonNull(rechazos);
    }

    @Override
    public LimiteDePlan ejecutar(ContextoDeLlamada contexto, UUID negocioId, SolicitudDeLimitesDePlan solicitud, Long version) {
        LimiteDePlan[] antes = new LimiteDePlan[1];
        return operacionAuditada.ejecutar(
                () -> PoliticaDeAdministracion.exigirAdmin(contexto.actor()),
                negocioId,
                () -> {
                    // Con candado: dos administradores a la vez sobre un negocio sin fila no chocan en la llave primaria (el segundo ve la fila).
                    Negocio negocio = negocios.buscarBloqueando(negocioId).orElseThrow(NegocioNoEncontrado::new);
                    PoliticaDeNegocios.exigirQueNoSeaSuyo(contexto.actor(), negocio);
                    Integer productos = Cantidad.enteraONula(solicitud.maxProductos(), "el límite de productos");
                    Integer unidades = Cantidad.enteraONula(solicitud.maxUnidades(), "el límite de unidades");
                    Integer fotos = Cantidad.enteraONula(solicitud.maxFotos(), "el límite de fotos");
                    Integer zonas = Cantidad.enteraONula(solicitud.maxZonas(), "el límite de zonas");
                    Instant ahora = reloj.ahora();
                    Optional<LimiteDePlan> actual = limites.buscar(negocioId);
                    if (actual.isEmpty()) {
                        if (version != null) {
                            throw new VersionDesactualizada();
                        }
                        LimiteDePlan nuevo = LimiteDePlan.nuevo(negocioId, productos, unidades, fotos, zonas, ahora);
                        limites.guardarNuevo(nuevo);
                        return nuevo;
                    }
                    antes[0] = actual.get();
                    if (version == null) {
                        throw new SolicitudDeCatalogoInvalida("Falta la versión de los límites que se leyeron");
                    }
                    if (version != null && version != actual.get().version()) {
                        throw new VersionDesactualizada();
                    }
                    return limites.actualizar(actual.get().con(productos, unidades, fotos, zonas, ahora));
                },
                guardado -> EventosDeProducto.limitesFijados(ACCION, llamada(contexto), EventosDeNegocio.PERMISO_ADMIN,
                        antes[0], guardado),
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
        return EventosDeNegocio.rechazo(ACCION, EventosDeProducto.ENTIDAD_LIMITE, llamada(contexto), negocioId, motivo);
    }
}
