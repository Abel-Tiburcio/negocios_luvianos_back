package mx.rutaluvianos.catalogo.application.caso;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeAtributo;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeCambioDeAtributo;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarAtributos;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioAtributosDeCategoria;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditados;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaDeAdministracion;
import mx.rutaluvianos.catalogo.domain.error.AtributoNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoEncontrada;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.error.NombreRepetido;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAdministracion;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;
import mx.rutaluvianos.catalogo.domain.valor.PermisoUsado;

/**
 * Agrega y cambia atributos de categoría. Mismo orden y misma auditoría que {@link ServicioAdministrarCategorias}.
 *
 * <p>Regla de nombres: único por categoría (docs/86 K10). Como las hijas heredan los atributos de su padre, también
 * se rechaza un nombre que ya tenga el padre o alguna hija (si no, una hija vería dos atributos con el mismo nombre).</p>
 */
public final class ServicioAdministrarAtributos implements AdministrarAtributos {

    static final String ACCION_AGREGAR = "AGREGAR_ATRIBUTO_CATEGORIA";
    static final String ACCION_CAMBIAR = "CAMBIAR_ATRIBUTO_CATEGORIA";
    static final String ENTIDAD = "atributo_categoria";
    static final String MENSAJE_REPETIDO = "Ya hay un atributo con ese nombre en esa categoría, en su padre o en sus hijas";

    private final OperacionAuditadaDeAdministracion operacionAuditada;
    private final RepositorioCategorias categorias;
    private final RepositorioAtributosDeCategoria atributos;
    private final GeneradorId ids;
    private final Reloj reloj;
    private final FiltroDeRechazosAuditados rechazos;

    public ServicioAdministrarAtributos(OperacionAuditadaDeAdministracion operacionAuditada,
            RepositorioCategorias categorias, RepositorioAtributosDeCategoria atributos, GeneradorId ids, Reloj reloj,
            FiltroDeRechazosAuditados rechazos) {
        this.operacionAuditada = Objects.requireNonNull(operacionAuditada);
        this.categorias = Objects.requireNonNull(categorias);
        this.atributos = Objects.requireNonNull(atributos);
        this.ids = Objects.requireNonNull(ids);
        this.reloj = Objects.requireNonNull(reloj);
        this.rechazos = Objects.requireNonNull(rechazos);
    }

    @Override
    public AtributoDeCategoria agregar(ContextoDeLlamada contexto, SolicitudDeAtributo solicitud) {
        return operacionAuditada.ejecutar(
                () -> PoliticaDeAdministracion.exigirAdmin(contexto.actor()),
                () -> {
                    NombreDeCatalogo nombre = NombreDeCatalogo.de(solicitud.nombre());
                    if (solicitud.nivel() == null) {
                        throw new SolicitudDeCatalogoInvalida("Falta el nivel del atributo (PRODUCTO o ARTICULO)");
                    }
                    Categoria categoria = categorias.buscar(solicitud.categoriaId()).orElseThrow(CategoriaNoEncontrada::new);
                    AtributoDeCategoria nuevo = AtributoDeCategoria.nuevo(ids.nuevo(), categoria, nombre,
                            solicitud.nivel(), Boolean.TRUE.equals(solicitud.obligatorio()),
                            Boolean.TRUE.equals(solicitud.visibleEnFiltro()), reloj.ahora());
                    comprobarNombreLibre(categoria, nombre, null);
                    atributos.guardar(nuevo);
                    return nuevo;
                },
                creado -> exito(contexto, ACCION_AGREGAR, creado.id(), null, datos(creado)),
                rechazo -> rechazo(contexto, ACCION_AGREGAR, null, rechazo));
    }

    @Override
    public AtributoDeCategoria cambiar(ContextoDeLlamada contexto, SolicitudDeCambioDeAtributo solicitud) {
        List<Map<String, Object>> antes = new ArrayList<>(1);
        return operacionAuditada.ejecutar(
                () -> PoliticaDeAdministracion.exigirAdmin(contexto.actor()),
                () -> {
                    if (solicitud.version() == null) {
                        throw new SolicitudDeCatalogoInvalida("Falta la versión que viste del atributo");
                    }
                    Categoria categoria = categorias.buscar(solicitud.categoriaId()).orElseThrow(CategoriaNoEncontrada::new);
                    AtributoDeCategoria actual = atributos.buscar(solicitud.atributoId())
                            .filter(a -> a.categoriaId().equals(categoria.id()))
                            .orElseThrow(AtributoNoEncontrado::new);
                    antes.add(datos(actual));
                    NombreDeCatalogo nombre = solicitud.nombre() == null ? actual.nombre()
                            : NombreDeCatalogo.de(solicitud.nombre());
                    AtributoDeCategoria cambiado = actual.cambiar(categoria, nombre,
                            solicitud.obligatorio() == null ? actual.obligatorio() : solicitud.obligatorio(),
                            solicitud.visibleEnFiltro() == null ? actual.visibleEnFiltro() : solicitud.visibleEnFiltro(),
                            solicitud.version(), reloj.ahora());
                    if (!nombre.normalizado().equals(actual.nombre().normalizado())) {
                        comprobarNombreLibre(categoria, nombre, actual.id());
                    }
                    return atributos.actualizar(cambiado);
                },
                guardado -> exito(contexto, ACCION_CAMBIAR, guardado.id(), antes.getFirst(), datos(guardado)),
                rechazo -> rechazo(contexto, ACCION_CAMBIAR, solicitud.atributoId(), rechazo));
    }

    /** El nombre no está en la categoría, en su padre ni en sus hijas (salvo el atributo que se está cambiando). */
    private void comprobarNombreLibre(Categoria categoria, NombreDeCatalogo nombre, UUID exceptoAtributoId) {
        List<UUID> linaje = new ArrayList<>();
        linaje.add(categoria.id());
        if (categoria.padreId() != null) {
            linaje.add(categoria.padreId());
        }
        categorias.listarHijas(categoria.id()).forEach(hija -> linaje.add(hija.id()));
        boolean repetido = atributos.listarDe(linaje).stream()
                .filter(a -> !a.id().equals(exceptoAtributoId))
                .anyMatch(a -> a.nombre().normalizado().equals(nombre.normalizado()));
        if (repetido) {
            throw new NombreRepetido(MENSAJE_REPETIDO);
        }
    }

    private static Map<String, Object> datos(AtributoDeCategoria atributo) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("categoriaId", atributo.categoriaId().toString());
        datos.put("nombre", atributo.nombre().texto());
        datos.put("nivel", atributo.nivel().name());
        datos.put("obligatorio", atributo.obligatorio());
        datos.put("visibleEnFiltro", atributo.visibleEnFiltro());
        datos.put("version", atributo.version());
        return datos;
    }

    private EventoDeAuditoria exito(ContextoDeLlamada contexto, String accion, UUID id,
            Map<String, Object> antes, Map<String, Object> despues) {
        return EventoDeAuditoria.nuevo(accion, ENTIDAD, ResultadoDeAuditoria.OK, contexto.origen(), reloj.ahora())
                .porUsuario(contexto.actor().usuarioId())
                .sobre(id)
                .conPermiso(new PermisoUsado(ServicioAdministrarCategorias.TIPO_DE_PERMISO, ServicioAdministrarCategorias.PERMISO))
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
