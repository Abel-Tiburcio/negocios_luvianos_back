package mx.rutaluvianos.catalogo.domain.valor;

import java.util.UUID;
import java.util.regex.Pattern;

import mx.rutaluvianos.catalogo.domain.estado.TamanoDeImagen;

/**
 * La ruta RELATIVA de un archivo de foto: {@code <negocio>/<foto>_<tamaño>.webp}, siempre armada por el servidor con
 * identificadores (UUID), nunca con el nombre que trajo el archivo (docs/90 F11). No depende del almacenamiento: hoy es una
 * carpeta del servidor, mañana el mismo texto es la llave de un objeto en MinIO (docs/90 decisión 1).
 */
public final class RutaDeImagen {

    private static final String UUID_MINUSCULAS = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    /** La única forma de ruta que existe; todo lo demás (con {@code ..}, barras de más, mayúsculas) es inválido. */
    private static final Pattern FORMA = Pattern.compile("(%s)/(%s)_(200|600|1200)\\.webp".formatted(UUID_MINUSCULAS, UUID_MINUSCULAS));

    private RutaDeImagen() {
    }

    public static String de(UUID negocioId, UUID imagenId, TamanoDeImagen tamano) {
        return "%s/%s_%d.webp".formatted(negocioId, imagenId, tamano.ladoMayor());
    }

    /** {@code true} si el texto tiene exactamente la forma de una ruta de foto del servidor. */
    public static boolean esValida(String ruta) {
        return ruta != null && FORMA.matcher(ruta).matches();
    }

    /** El negocio al que pertenece la ruta; solo para rutas válidas. */
    public static UUID negocioDe(String ruta) {
        return UUID.fromString(ruta.substring(0, ruta.indexOf('/')));
    }
}
