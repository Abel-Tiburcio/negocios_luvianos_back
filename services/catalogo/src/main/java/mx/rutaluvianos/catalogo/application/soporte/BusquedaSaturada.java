package mx.rutaluvianos.catalogo.application.soporte;

/**
 * Ya hay tantas búsquedas en curso como el tope permite y no se liberó un turno a tiempo. Sale como 503 con texto fijo y
 * {@code Retry-After}. La espera es ANTES de pedir una conexión a la base: así una ráfaga de búsquedas caras no agota el pool y el
 * resto del catálogo (productos, negocios, fotos) sigue atendiendo.
 */
public class BusquedaSaturada extends ServicioNoDisponible {

    private static final long serialVersionUID = 1L;

    /** El texto que ve la persona. */
    public static final String MENSAJE = "Hay muchas búsquedas en este momento. Intenta de nuevo en unos segundos";

    public BusquedaSaturada() {
        super(MENSAJE);
    }
}
