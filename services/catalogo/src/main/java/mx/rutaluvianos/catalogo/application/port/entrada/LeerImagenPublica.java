package mx.rutaluvianos.catalogo.application.port.entrada;


/**
 * El archivo de una foto, para servirlo sin sesión (docs/90 F19). Solo sirve archivos WebP con la ruta que arma el servidor,
 * dentro del espacio del negocio dueño; cualquier otra cosa (otro negocio, {@code ..}, un nombre raro) es el mismo 404.
 */
public interface LeerImagenPublica {

    /** @throws mx.rutaluvianos.catalogo.domain.error.ImagenNoEncontrada si no hay tal archivo */
    byte[] ejecutar(String negocio, String archivo);
}
