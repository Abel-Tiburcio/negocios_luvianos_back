package mx.rutaluvianos.catalogo.application.soporte;

/**
 * No se pudo escribir la auditoría; la operación sensible <strong>no se hace</strong> (decisión 254/261).
 *
 * <p>No es un {@code ErrorDominio}: es un fallo de infraestructura y sale como 500 sin detalles.
 * <strong>No encadena la causa</strong>: el error de la base suele traer la fila entera (IP, datos) y el
 * manejador registra la cadena de causas. Solo se conserva la acción, la clase del fallo y el SQLState.</p>
 */
public class AuditoriaNoRegistrada extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AuditoriaNoRegistrada(String accion, String claseDelFallo, String estadoSql) {
        super("No se pudo registrar la auditoria de la accion %s (fallo: %s, SQLState: %s)"
                .formatted(accion, claseDelFallo, estadoSql == null ? "n/a" : estadoSql));
    }
}
