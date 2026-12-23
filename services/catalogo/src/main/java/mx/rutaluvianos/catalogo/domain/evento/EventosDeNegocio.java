package mx.rutaluvianos.catalogo.domain.evento;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.modelo.CategoriaAutorizada;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.PermisoUsado;
import mx.rutaluvianos.catalogo.domain.valor.TramoDeHorario;

/**
 * Cómo se anotan en la auditoría los hechos del negocio (docs/87 N24): una fila por cambio, con acción, antes y después.
 * El teléfono se anota enmascarado (solo los últimos 4 dígitos); el resto de los datos del negocio no son secretos, y
 * {@code SaneadorDeDatosAuditados} tapa cualquier clave que huela a secreto antes de guardar. Un rechazo anota solo la
 * clase del motivo, nunca lo que escribió la persona.
 */
public final class EventosDeNegocio {

    public static final String ENTIDAD = "negocio";
    public static final String ENTIDAD_CATEGORIA_AUTORIZADA = "negocio_categoria_autorizada";
    public static final String TIPO_DE_PERMISO = "rol";
    public static final String PERMISO_ADMIN = "admin";

    private EventosDeNegocio() {
    }

    /** Quién, desde dónde: lo que viene de la llamada. */
    public record Llamada(UUID usuario, OrigenDeAuditoria origen, String ip, String userAgent, Instant ahora) {
    }

    /** El hecho salió bien: {@code antes} es {@code null} al crear. */
    public static EventoDeAuditoria exito(String accion, Llamada llamada, String permisoRef, Negocio antes, Negocio despues) {
        return EventoDeAuditoria.nuevo(accion, ENTIDAD, ResultadoDeAuditoria.OK, llamada.origen(), llamada.ahora())
                .porUsuario(llamada.usuario())
                .sobre(despues.id())
                .delNegocio(despues.id())
                .conPermiso(new PermisoUsado(TIPO_DE_PERMISO, permisoRef))
                .desde(llamada.ip(), llamada.userAgent())
                .conDatos(antes == null ? null : datos(antes), datos(despues));
    }

    /** La categoría autorizada: el negocio es el de la autorización. */
    public static EventoDeAuditoria categoriaAutorizada(String accion, Llamada llamada, CategoriaAutorizada autorizada) {
        Map<String, Object> despues = new LinkedHashMap<>();
        despues.put("categoriaId", autorizada.categoriaId().toString());
        despues.put("evidencia", autorizada.evidencia().texto());
        despues.put("autorizadoPor", autorizada.autorizadoPor().toString());
        return EventoDeAuditoria.nuevo(accion, ENTIDAD_CATEGORIA_AUTORIZADA, ResultadoDeAuditoria.OK, llamada.origen(),
                        llamada.ahora())
                .porUsuario(llamada.usuario())
                .sobre(autorizada.id())
                .delNegocio(autorizada.negocioId())
                .conPermiso(new PermisoUsado(TIPO_DE_PERMISO, PERMISO_ADMIN))
                .desde(llamada.ip(), llamada.userAgent())
                .conDatos(null, despues);
    }

    /** El hecho fue rechazado: solo la clase del motivo (el mensaje puede traer lo que escribió la persona). */
    public static EventoDeAuditoria rechazo(String accion, String entidad, Llamada llamada, UUID negocioId, ErrorDominio motivo) {
        return EventoDeAuditoria.nuevo(accion, entidad, ResultadoDeAuditoria.NEGADO, llamada.origen(), llamada.ahora())
                .porUsuario(llamada.usuario())
                .delNegocio(negocioId)
                .desde(llamada.ip(), llamada.userAgent())
                .conDatos(null, Map.of("motivo", motivo.getClass().getSimpleName()));
    }

    /** Los datos que se anotan de un negocio. */
    public static Map<String, Object> datos(Negocio negocio) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("nombre", negocio.nombre().texto());
        datos.put("descripcion", negocio.descripcion());
        datos.put("estado", negocio.estado().name());
        datos.put("telefono", negocio.telefono() == null ? null : negocio.telefono().enmascarado());
        datos.put("categoriaPrincipalId", texto(negocio.categoriaPrincipalId()));
        datos.put("municipioId", texto(negocio.municipioId()));
        datos.put("motivoRechazo", negocio.motivoRechazo());
        datos.put("motivoSuspension", negocio.motivoSuspension());
        datos.put("version", negocio.version());
        if (negocio.sucursal() != null) {
            datos.put("direccion", negocio.sucursal().direccion() == null ? null : negocio.sucursal().direccion().texto());
            datos.put("lat", negocio.sucursal().pin() == null ? null : negocio.sucursal().pin().lat().toPlainString());
            datos.put("lng", negocio.sucursal().pin() == null ? null : negocio.sucursal().pin().lng().toPlainString());
            datos.put("zonaId", texto(negocio.sucursal().zonaId()));
            datos.put("horario", negocio.sucursal().horario() == null ? null : horario(negocio.sucursal().horario().tramos()));
        }
        return datos;
    }

    private static List<Object> horario(List<TramoDeHorario> tramos) {
        List<Object> lista = new ArrayList<>();
        for (TramoDeHorario tramo : tramos) {
            lista.add("%s %s-%s".formatted(tramo.dia(), tramo.abre(), tramo.cierra()));
        }
        return lista;
    }

    private static String texto(UUID id) {
        return id == null ? null : id.toString();
    }
}
