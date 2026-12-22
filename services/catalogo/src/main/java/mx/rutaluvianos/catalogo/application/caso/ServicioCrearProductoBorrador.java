package mx.rutaluvianos.catalogo.application.caso;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeProductoBorrador;
import mx.rutaluvianos.catalogo.application.port.entrada.CrearProductoBorrador;
import mx.rutaluvianos.catalogo.application.dto.TopeDeTasa;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.LimitadorDeTasa;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditada;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAcceso;
import mx.rutaluvianos.catalogo.domain.valor.AsignacionDeRol;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.PermisoUsado;

/**
 * Crea un producto en borrador. Orden: (1) permiso, antes de tocar nada; (2) dentro de una transacción
 * con el negocio activo fijado, comprueba que el negocio exista y guarda; (3) deja la auditoría en la
 * misma transacción. Cada rechazo (sin permiso, negocio inexistente) también queda auditado, <strong>pero
 * con tope</strong>: cualquier cuenta puede provocar rechazos a voluntad, y la tabla de auditoría es inmutable.
 * Por eso un mismo rechazo (usuario, negocio, acción, motivo) se anota una sola vez por ventana y cada usuario
 * tiene además un máximo de rechazos anotados por ventana; los demás no se escriben (solo se cuentan en el
 * registro, a nivel bajo y sin datos de nadie).
 */
public final class ServicioCrearProductoBorrador implements CrearProductoBorrador {

    static final String ACCION = "CREAR_PRODUCTO_BORRADOR";
    static final String ENTIDAD = "producto";
    static final String TIPO_DE_PERMISO = "rol";

    private final OperacionAuditada operacionAuditada;
    private final RepositorioNegocios negocios;
    private final RepositorioProductos productos;
    private final GeneradorId ids;
    private final Reloj reloj;
    private final LimitadorDeTasa limitador;
    private final TopeDeTasa topeDeRechazoRepetido;
    private final TopeDeTasa topeDeRechazosPorUsuario;
    private final java.util.concurrent.atomic.AtomicLong rechazosSinAnotar = new java.util.concurrent.atomic.AtomicLong();

    public ServicioCrearProductoBorrador(OperacionAuditada operacionAuditada, RepositorioNegocios negocios,
            RepositorioProductos productos, GeneradorId ids, Reloj reloj, LimitadorDeTasa limitador,
            TopeDeTasa topeDeRechazoRepetido, TopeDeTasa topeDeRechazosPorUsuario) {
        this.operacionAuditada = Objects.requireNonNull(operacionAuditada);
        this.negocios = Objects.requireNonNull(negocios);
        this.productos = Objects.requireNonNull(productos);
        this.ids = Objects.requireNonNull(ids);
        this.reloj = Objects.requireNonNull(reloj);
        this.limitador = Objects.requireNonNull(limitador);
        this.topeDeRechazoRepetido = Objects.requireNonNull(topeDeRechazoRepetido);
        this.topeDeRechazosPorUsuario = Objects.requireNonNull(topeDeRechazosPorUsuario);
    }

    /** Cuántos rechazos no se anotaron en la auditoría por repetirse o por pasar el tope (para pruebas y métricas). */
    public long rechazosSinAnotar() {
        return rechazosSinAnotar.get();
    }

    @Override
    public Producto ejecutar(ContextoDeLlamada contexto, SolicitudDeProductoBorrador solicitud) {
        UUID negocioId = solicitud.negocioId();
        AsignacionDeRol[] rolUsado = new AsignacionDeRol[1];
        return operacionAuditada.ejecutar(
                () -> rolUsado[0] = PoliticaDeAcceso.exigirEscribir(contexto.actor(), negocioId),
                negocioId,
                () -> {
                    if (!negocios.existe(negocioId)) {
                        throw new NegocioNoEncontrado();
                    }
                    Producto producto = Producto.borrador(ids.nuevo(), negocioId, solicitud.nombre(),
                            solicitud.descripcion(), reloj.ahora());
                    productos.guardar(producto);
                    return producto;
                },
                producto -> exito(contexto, rolUsado[0], producto),
                rechazo -> rechazo(contexto, negocioId, rechazo));
    }

    private EventoDeAuditoria exito(ContextoDeLlamada contexto, AsignacionDeRol rol, Producto producto) {
        Map<String, Object> despues = new LinkedHashMap<>();
        despues.put("nombre", producto.nombre());
        despues.put("estado", producto.estado().name());
        return EventoDeAuditoria.nuevo(ACCION, ENTIDAD, ResultadoDeAuditoria.OK, contexto.origen(), reloj.ahora())
                .porUsuario(contexto.actor().usuarioId())
                .sobre(producto.id())
                .delNegocio(producto.negocioId())
                .conPermiso(new PermisoUsado(TIPO_DE_PERMISO, rol.comoTexto()))
                .desde(contexto.ip(), contexto.userAgent())
                .conDatos(null, despues);
    }

    private EventoDeAuditoria rechazo(ContextoDeLlamada contexto, UUID negocioId, ErrorDominio motivo) {
        UUID usuario = contexto.actor().usuarioId();
        String motivoClase = motivo.getClass().getSimpleName();
        boolean esNuevo = limitador.intentar(
                "rechazo:%s:%s:%s:%s".formatted(usuario, negocioId, ACCION, motivoClase), topeDeRechazoRepetido).permitida();
        boolean cabeParaElUsuario = esNuevo
                && limitador.intentar("rechazos-de:%s".formatted(usuario), topeDeRechazosPorUsuario).permitida();
        if (!cabeParaElUsuario) {
            rechazosSinAnotar.incrementAndGet();
            return null;
        }
        return EventoDeAuditoria.nuevo(ACCION, ENTIDAD, ResultadoDeAuditoria.NEGADO, contexto.origen(), reloj.ahora())
                .porUsuario(contexto.actor().usuarioId())
                .delNegocio(negocioId)
                .desde(contexto.ip(), contexto.userAgent())
                .conDatos(null, Map.of("motivo", motivoClase));
    }
}
