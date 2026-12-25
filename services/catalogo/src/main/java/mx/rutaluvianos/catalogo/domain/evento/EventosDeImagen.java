package mx.rutaluvianos.catalogo.domain.evento;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio.Llamada;
import mx.rutaluvianos.catalogo.domain.modelo.ImagenProducto;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.PermisoUsado;

/**
 * Cómo se anotan en la auditoría las fotos (docs/90 F21): subir, borrar, reordenar y marcar la principal, con el antes y el
 * después. Solo van cantidades, identificadores y pesos en bytes: <strong>nunca el contenido de la foto, ni el nombre original del
 * archivo, ni una ruta</strong>.
 */
public final class EventosDeImagen {

    public static final String ENTIDAD_IMAGEN = "imagen_producto";

    private EventosDeImagen() {
    }

    /** Una foto nueva: antes solo la cantidad de fotos; después la cantidad, la foto, su lugar y lo que pesan sus tres tamaños. */
    public static EventoDeAuditoria subida(String accion, Llamada llamada, String permisoRef, int fotosAntes,
            ImagenProducto nueva, int fotosDespues) {
        Map<String, Object> antes = new LinkedHashMap<>();
        antes.put("cantidadDeFotos", fotosAntes);
        Map<String, Object> despues = resumen(nueva);
        despues.put("cantidadDeFotos", fotosDespues);
        return evento(accion, llamada, permisoRef, nueva.id(), nueva.negocioId(), antes, despues);
    }

    /** Una foto borrada: antes ella y la cantidad; después la cantidad y cuál quedó como principal. */
    public static EventoDeAuditoria borrada(String accion, Llamada llamada, String permisoRef, int fotosAntes,
            ImagenProducto borrada, int fotosDespues, UUID principalDespues) {
        Map<String, Object> antes = resumen(borrada);
        antes.put("cantidadDeFotos", fotosAntes);
        Map<String, Object> despues = new LinkedHashMap<>();
        despues.put("cantidadDeFotos", fotosDespues);
        despues.put("principalId", principalDespues == null ? null : principalDespues.toString());
        return evento(accion, llamada, permisoRef, borrada.id(), borrada.negocioId(), antes, despues);
    }

    /** Un cambio del orden o de la principal de las fotos de un producto: el orden y la principal de antes y de después. */
    public static EventoDeAuditoria reordenada(String accion, Llamada llamada, String permisoRef, UUID productoId,
            UUID negocioId, List<ImagenProducto> antes, List<ImagenProducto> despues) {
        return evento(accion, llamada, permisoRef, productoId, negocioId, fila(antes), fila(despues));
    }

    private static Map<String, Object> fila(List<ImagenProducto> fotos) {
        Map<String, Object> datos = new LinkedHashMap<>();
        List<Object> orden = new ArrayList<>();
        UUID principal = null;
        for (ImagenProducto foto : fotos) {
            orden.add(foto.id().toString());
            if (foto.principal()) {
                principal = foto.id();
            }
        }
        datos.put("cantidadDeFotos", fotos.size());
        datos.put("orden", orden);
        datos.put("principalId", principal == null ? null : principal.toString());
        return datos;
    }

    private static Map<String, Object> resumen(ImagenProducto foto) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("imagenId", foto.id().toString());
        datos.put("productoId", foto.productoId().toString());
        datos.put("lugar", foto.orden());
        datos.put("principal", foto.principal());
        datos.put("bytesDe200", foto.bytes200());
        datos.put("bytesDe600", foto.bytes600());
        datos.put("bytesDe1200", foto.bytes1200());
        return datos;
    }

    private static EventoDeAuditoria evento(String accion, Llamada llamada, String permisoRef, UUID entidadId, UUID negocioId,
            Map<String, Object> antes, Map<String, Object> despues) {
        return EventoDeAuditoria.nuevo(accion, ENTIDAD_IMAGEN, ResultadoDeAuditoria.OK, llamada.origen(), llamada.ahora())
                .porUsuario(llamada.usuario())
                .sobre(entidadId)
                .delNegocio(negocioId)
                .conPermiso(new PermisoUsado(EventosDeNegocio.TIPO_DE_PERMISO, permisoRef))
                .desde(llamada.ip(), llamada.userAgent())
                .conDatos(antes, despues);
    }
}
