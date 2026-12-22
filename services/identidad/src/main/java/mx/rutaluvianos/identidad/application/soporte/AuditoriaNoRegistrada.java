package mx.rutaluvianos.identidad.application.soporte;

/**
 * No se pudo escribir la auditoria; por la decision 254 la operacion sensible <strong>no se
 * hace</strong>.
 *
 * <p>No es un {@code ErrorDominio}: no es algo que la persona pueda corregir, es un fallo de
 * infraestructura, y por eso sale como error interno (500) sin detalles.</p>
 *
 * <p><strong>No encadena la causa original.</strong> El error de la base suele traer la fila entera
 * que no se pudo insertar (IP, user-agent, datos antes y despues) y el manejador de errores
 * registra la cadena de causas: encadenarla filtraria esos datos al log. Solo se conserva lo que
 * no tiene contenido: la accion, la clase del fallo y el SQLState.</p>
 */
public class AuditoriaNoRegistrada extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @param accion       la accion que se queria auditar (texto estable, no sensible)
     * @param claseDelFallo nombre de la clase de la excepcion original, sin su mensaje
     * @param estadoSql    SQLState del fallo, o {@code null} si no era de la base
     */
    public AuditoriaNoRegistrada(String accion, String claseDelFallo, String estadoSql) {
        super("No se pudo registrar la auditoria de la accion %s (fallo: %s, SQLState: %s)"
                .formatted(accion, claseDelFallo, estadoSql == null ? "n/a" : estadoSql));
    }
}
