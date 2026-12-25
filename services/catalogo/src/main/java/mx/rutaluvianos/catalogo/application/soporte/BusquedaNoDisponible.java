package mx.rutaluvianos.catalogo.application.soporte;

/**
 * La base falló a media búsqueda (permiso roto, tiempo agotado, conexión caída). Sale como 503 con un texto fijo: ni el SQL ni los
 * nombres de tablas ni lo que se buscó viajan en este error (ni en su causa: no se encadena la excepción de la base, que puede
 * traer el valor buscado). Solo queda el estado SQL, que no depende de la petición.
 */
public class BusquedaNoDisponible extends ServicioNoDisponible {

    private static final long serialVersionUID = 1L;

    /** El texto que ve la persona. */
    public static final String MENSAJE = "No se pudo hacer la búsqueda en este momento. Intenta de nuevo";

    private final String estadoSql;

    /** @param estadoSql el SQLSTATE de la falla ({@code null} si no hubo uno); es un código de 5 caracteres, no un texto de la base */
    public BusquedaNoDisponible(String estadoSql) {
        super(MENSAJE);
        this.estadoSql = estadoSql;
    }

    public String estadoSql() {
        return estadoSql;
    }
}
