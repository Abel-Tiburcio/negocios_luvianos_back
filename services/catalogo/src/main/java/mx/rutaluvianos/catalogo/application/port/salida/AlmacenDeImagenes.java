package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.Optional;

/**
 * Puerto de salida del almacenamiento de los archivos de las fotos (docs/90 decisión 1). Hoy lo implementa una carpeta del
 * servidor; MinIO (docs/23) se conecta después sin tocar el núcleo. Las rutas son las RELATIVAS que arma
 * {@code RutaDeImagen}: el adaptador rechaza cualquier otra forma, así que nada escribe ni lee fuera de su espacio.
 *
 * <p>Escribir es <strong>todo o nada</strong> por archivo: o queda completo o no queda nada (sin archivos a medias).</p>
 */
public interface AlmacenDeImagenes {

    /**
     * Guarda un archivo completo.
     *
     * @throws mx.rutaluvianos.catalogo.application.soporte.AlmacenamientoNoDisponible si no se pudo escribir (sin detalles internos)
     */
    void guardar(String ruta, byte[] contenido);

    /**
     * Borra un archivo; si ya no existe no es un error.
     *
     * @throws mx.rutaluvianos.catalogo.application.soporte.AlmacenamientoNoDisponible si no se pudo borrar
     */
    void eliminar(String ruta);

    /** El contenido del archivo, o vacío si la ruta no es válida, no existe o no es un archivo normal de su espacio. */
    Optional<byte[]> leer(String ruta);
}
