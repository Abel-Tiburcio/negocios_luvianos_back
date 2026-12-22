package mx.rutaluvianos.catalogo.application.caso;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeCambioDeCategoria;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeCategoria;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditados;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaDeAdministracion;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoEncontrada;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.error.NombreRepetido;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;
import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAdministracion;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;
import mx.rutaluvianos.catalogo.domain.valor.PermisoUsado;

/**
 * Crea y cambia categorías. Orden: (1) ser admin con el segundo paso, antes de tocar nada; (2) dentro de una
 * transacción de administrador, validar y guardar; (3) la auditoría en la misma transacción (con el antes y el
 * después). Si la auditoría falla, el cambio se deshace. Un rechazo también deja rastro, con tope (ver
 * {@link FiltroDeRechazosAuditados}): intentar abrir una prohibida, por ejemplo, queda anotado.
 */
public final class ServicioAdministrarCategorias implements AdministrarCategorias {

    static final String ACCION_CREAR = "CREAR_CATEGORIA";
    static final String ACCION_CAMBIAR = "CAMBIAR_CATEGORIA";
    static final String ENTIDAD = "categoria";
    static final String TIPO_DE_PERMISO = "rol";
    static final String PERMISO = "admin";

    private final OperacionAuditadaDeAdministracion operacionAuditada;
    private final RepositorioCategorias categorias;
    private final GeneradorId ids;
    private final Reloj reloj;
    private final FiltroDeRechazosAuditados rechazos;

    public ServicioAdministrarCategorias(OperacionAuditadaDeAdministracion operacionAuditada,
            RepositorioCategorias categorias, GeneradorId ids, Reloj reloj, FiltroDeRechazosAuditados rechazos) {
        this.operacionAuditada = Objects.requireNonNull(operacionAuditada);
        this.categorias = Objects.requireNonNull(categorias);
        this.ids = Objects.requireNonNull(ids);
        this.reloj = Objects.requireNonNull(reloj);
        this.rechazos = Objects.requireNonNull(rechazos);
    }

    @Override
    public Categoria crear(ContextoDeLlamada contexto, SolicitudDeCategoria solicitud) {
        return operacionAuditada.ejecutar(
                () -> PoliticaDeAdministracion.exigirAdmin(contexto.actor()),
                () -> {
                    NombreDeCatalogo nombre = NombreDeCatalogo.de(solicitud.nombre());
                    Categoria padre = solicitud.padreId() == null ? null
                            : categorias.buscar(solicitud.padreId()).orElseThrow(CategoriaNoEncontrada::new);
                    EstadoDeApertura estado = solicitud.estado() == null ? EstadoDeApertura.CERRADA : solicitud.estado();
                    Categoria nueva = Categoria.nueva(ids.nuevo(), padre, nombre, estado, reloj.ahora());
                    if (categorias.existeNombre(nueva.padreId(), nombre.normalizado(), null)) {
                        throw new NombreRepetido("Ya hay una categoría con ese nombre en ese lugar del árbol");
                    }
                    categorias.guardar(nueva);
                    return nueva;
                },
                creada -> exito(contexto, ACCION_CREAR, creada.id(), null, datos(creada)),
                rechazo -> rechazo(contexto, ACCION_CREAR, null, rechazo));
    }

    @Override
    public Categoria cambiar(ContextoDeLlamada contexto, SolicitudDeCambioDeCategoria solicitud) {
        List<Map<String, Object>> antes = new ArrayList<>(1);
        return operacionAuditada.ejecutar(
                () -> PoliticaDeAdministracion.exigirAdmin(contexto.actor()),
                () -> {
                    if (solicitud.version() == null) {
                        throw new SolicitudDeCatalogoInvalida("Falta la versión que viste de la categoría");
                    }
                    Categoria actual = categorias.buscar(solicitud.categoriaId()).orElseThrow(CategoriaNoEncontrada::new);
                    antes.add(datos(actual));
                    NombreDeCatalogo nombre = solicitud.nombre() == null ? actual.nombre()
                            : NombreDeCatalogo.de(solicitud.nombre());
                    EstadoDeApertura estado = solicitud.estado() == null ? actual.estado() : solicitud.estado();
                    Categoria cambiada = actual.cambiar(nombre, estado, solicitud.version(), reloj.ahora());
                    if (!nombre.normalizado().equals(actual.nombre().normalizado())
                            && categorias.existeNombre(actual.padreId(), nombre.normalizado(), actual.id())) {
                        throw new NombreRepetido("Ya hay una categoría con ese nombre en ese lugar del árbol");
                    }
                    return categorias.actualizar(cambiada);
                },
                guardada -> exito(contexto, ACCION_CAMBIAR, guardada.id(), antes.getFirst(), datos(guardada)),
                rechazo -> rechazo(contexto, ACCION_CAMBIAR, solicitud.categoriaId(), rechazo));
    }

    private static Map<String, Object> datos(Categoria categoria) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("nombre", categoria.nombre().texto());
        datos.put("estadoApertura", categoria.estado().name());
        datos.put("padreId", categoria.padreId() == null ? null : categoria.padreId().toString());
        datos.put("version", categoria.version());
        return datos;
    }

    private EventoDeAuditoria exito(ContextoDeLlamada contexto, String accion, UUID id,
            Map<String, Object> antes, Map<String, Object> despues) {
        return EventoDeAuditoria.nuevo(accion, ENTIDAD, ResultadoDeAuditoria.OK, contexto.origen(), reloj.ahora())
                .porUsuario(contexto.actor().usuarioId())
                .sobre(id)
                .conPermiso(new PermisoUsado(TIPO_DE_PERMISO, PERMISO))
                .desde(contexto.ip(), contexto.userAgent())
                .conDatos(antes, despues);
    }

    private EventoDeAuditoria rechazo(ContextoDeLlamada contexto, String accion, UUID id, ErrorDominio motivo) {
        String clase = motivo.getClass().getSimpleName();
        if (!rechazos.anotar(contexto.actor().usuarioId(), accion, clase)) {
            return null;
        }
        return EventoDeAuditoria.nuevo(accion, ENTIDAD, ResultadoDeAuditoria.NEGADO, contexto.origen(), reloj.ahora())
                .porUsuario(contexto.actor().usuarioId())
                .sobre(id)
                .desde(contexto.ip(), contexto.userAgent())
                .conDatos(null, Map.of("motivo", clase));
    }
}
