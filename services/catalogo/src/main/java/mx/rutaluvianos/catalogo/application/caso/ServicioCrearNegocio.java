package mx.rutaluvianos.catalogo.application.caso;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.DatosDeNegocio;
import mx.rutaluvianos.catalogo.application.port.entrada.CrearNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditados;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditada;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeCategoriaDeNegocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeNegocios;
import mx.rutaluvianos.catalogo.domain.valor.CambiosDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio.Llamada;

/**
 * Crea un negocio en {@code BORRADOR}. Orden: (1) la cuenta debe estar verificada y activa, antes de abrir nada;
 * (2) el identificador se genera AQUÍ y la transacción lo fija como negocio activo (la RLS exige que lo que se escribe
 * sea del negocio activo, y un negocio nuevo todavía no existe en la base); (3) se valida, se comprueba la categoría
 * (sin autorizaciones: el negocio es nuevo) y se guarda; (4) la auditoría en la misma transacción. Quien crea queda como
 * dueña de ESE negocio por su {@code sub}, nunca por lo que diga el cuerpo.
 */
public final class ServicioCrearNegocio implements CrearNegocio {

    static final String ACCION = "CREAR_NEGOCIO";

    private final OperacionAuditada operacionAuditada;
    private final RepositorioNegocios negocios;
    private final RepositorioCategorias categorias;
    private final GeneradorId ids;
    private final Reloj reloj;
    private final FiltroDeRechazosAuditados rechazos;

    public ServicioCrearNegocio(OperacionAuditada operacionAuditada, RepositorioNegocios negocios,
            RepositorioCategorias categorias, GeneradorId ids, Reloj reloj, FiltroDeRechazosAuditados rechazos) {
        this.operacionAuditada = Objects.requireNonNull(operacionAuditada);
        this.negocios = Objects.requireNonNull(negocios);
        this.categorias = Objects.requireNonNull(categorias);
        this.ids = Objects.requireNonNull(ids);
        this.reloj = Objects.requireNonNull(reloj);
        this.rechazos = Objects.requireNonNull(rechazos);
    }

    @Override
    public Negocio ejecutar(ContextoDeLlamada contexto, DatosDeNegocio datos) {
        UUID negocioId = ids.nuevo();
        UUID sucursalId = ids.nuevo();
        UUID usuario = contexto.actor().usuarioId();
        return operacionAuditada.ejecutar(
                () -> PoliticaDeNegocios.exigirCuentaActiva(contexto.actor()),
                negocioId,
                () -> {
                    CambiosDeNegocio cambios = datos.aCambios();
                    Negocio nuevo = Negocio.nuevo(negocioId, usuario, cambios, sucursalId, reloj.ahora());
                    if (nuevo.categoriaPrincipalId() != null) {
                        PoliticaDeCategoriaDeNegocio.exigirElegible(nuevo.categoriaPrincipalId(), categorias::buscar, Set.of());
                    }
                    negocios.guardarNuevo(nuevo);
                    return nuevo;
                },
                creado -> EventosDeNegocio.exito(ACCION, llamada(contexto), "dueno:%s".formatted(negocioId), null, creado),
                rechazo -> rechazo(contexto, negocioId, rechazo));
    }

    private Llamada llamada(ContextoDeLlamada contexto) {
        return new Llamada(contexto.actor().usuarioId(), contexto.origen(), contexto.ip(), contexto.userAgent(), reloj.ahora());
    }

    private EventoDeAuditoria rechazo(ContextoDeLlamada contexto, UUID negocioId, ErrorDominio motivo) {
        if (!rechazos.anotar(contexto.actor().usuarioId(), ACCION, motivo.getClass().getSimpleName())) {
            return null;
        }
        return EventosDeNegocio.rechazo(ACCION, EventosDeNegocio.ENTIDAD, llamada(contexto), negocioId, motivo);
    }
}
