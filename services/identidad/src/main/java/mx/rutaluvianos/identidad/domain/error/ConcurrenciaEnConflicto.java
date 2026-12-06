package mx.rutaluvianos.identidad.domain.error;

/**
 * Otra operación cambió la misma fila entre la lectura y el guardado (decisión 158).
 *
 * <p>La lanza el adaptador de persistencia cuando el bloqueo optimista de JPA detecta que la
 * versión leída ya no es la de la base: el {@code UPDATE} afecta cero filas. Es un error de
 * negocio recuperable —la persona puede reintentar y la próxima lectura traerá los datos
 * frescos—, no un fallo del sistema.</p>
 *
 * <p>La API REST la responde como <strong>409 Conflict</strong> (docs/59 §5). El mensaje es fijo
 * a propósito: no revela qué campo cambió ni quién lo cambió.</p>
 */
public class ConcurrenciaEnConflicto extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Mensaje único que ve la persona; no dice qué dato cambió. */
    public static final String MENSAJE = "Otra operación cambió estos datos. Vuelve a intentarlo";

    public ConcurrenciaEnConflicto() {
        super(MENSAJE);
    }
}
