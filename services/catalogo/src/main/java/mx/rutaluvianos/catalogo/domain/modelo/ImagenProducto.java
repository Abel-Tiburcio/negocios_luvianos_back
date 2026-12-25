package mx.rutaluvianos.catalogo.domain.modelo;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.TamanoDeImagen;
import mx.rutaluvianos.catalogo.domain.valor.RutaDeImagen;

/**
 * Una foto de un producto (docs/84 §3, docs/90): tres archivos WebP ya recompuestos (200, 600 y 1,200 px) y su lugar en la fila de
 * fotos. El original NO se conserva ni se sirve (docs/90 decisión 5). Una foto es de UN negocio y UN producto, y ninguno de los dos
 * cambia. {@code orden} va de 1 a n sin huecos y exactamente una foto del producto es la {@code principal}.
 *
 * <p>Inmutable: mover la foto de lugar devuelve otra. Los tamaños en bytes se guardan para la auditoría (nunca el contenido ni el
 * nombre original).</p>
 *
 * @param version la que se leyó; la sube el almacenamiento al guardar un cambio
 */
public record ImagenProducto(UUID id, UUID negocioId, UUID productoId, int orden, boolean principal, String ruta200,
        String ruta600, String ruta1200, int bytes200, int bytes600, int bytes1200, long version, Instant creadoEn,
        Instant actualizadoEn) {

    public ImagenProducto {
        Objects.requireNonNull(id, "La foto necesita identificador");
        Objects.requireNonNull(negocioId, "La foto necesita negocio");
        Objects.requireNonNull(productoId, "La foto necesita producto");
        Objects.requireNonNull(creadoEn, "La foto necesita fecha de creacion");
        Objects.requireNonNull(actualizadoEn, "La foto necesita fecha de cambio");
        if (orden < 1) {
            throw new IllegalArgumentException("El orden de una foto empieza en 1");
        }
        for (String ruta : new String[] {ruta200, ruta600, ruta1200}) {
            if (!RutaDeImagen.esValida(ruta)) {
                throw new IllegalArgumentException("La ruta de una foto no tiene la forma que genera el servidor");
            }
        }
        if (bytes200 <= 0 || bytes600 <= 0 || bytes1200 <= 0) {
            throw new IllegalArgumentException("Cada tamaño de una foto pesa más de cero bytes");
        }
    }

    /** Una foto nueva con las rutas que genera el servidor a partir de sus identificadores. */
    public static ImagenProducto nueva(UUID id, UUID negocioId, UUID productoId, int orden, boolean principal, int bytes200,
            int bytes600, int bytes1200, Instant ahora) {
        return new ImagenProducto(id, negocioId, productoId, orden, principal,
                RutaDeImagen.de(negocioId, id, TamanoDeImagen.LADO_200), RutaDeImagen.de(negocioId, id, TamanoDeImagen.LADO_600),
                RutaDeImagen.de(negocioId, id, TamanoDeImagen.LADO_1200), bytes200, bytes600, bytes1200, 0L, ahora, ahora);
    }

    /** La misma foto en otro lugar de la fila y con otra marca de principal. */
    public ImagenProducto en(int nuevoOrden, boolean nuevaPrincipal, Instant ahora) {
        return new ImagenProducto(id, negocioId, productoId, nuevoOrden, nuevaPrincipal, ruta200, ruta600, ruta1200, bytes200,
                bytes600, bytes1200, version, creadoEn, ahora);
    }

    /** Las tres rutas de los archivos de esta foto, de menor a mayor. */
    public java.util.List<String> rutas() {
        return java.util.List.of(ruta200, ruta600, ruta1200);
    }

    /** Lo que pesan los tres archivos juntos, en bytes. */
    public long bytesTotales() {
        return (long) bytes200 + bytes600 + bytes1200;
    }
}
