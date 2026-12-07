package mx.rutaluvianos.identidad.domain.estado;

/**
 * Estado de una asignación de rol (docs/69 §4 y §6).
 *
 * <p>Solo {@link #ACTIVO} da permisos. {@link #REVOCADO} no borra la fila: la deja con su fecha de
 * fin para poder auditar quién podía qué y hasta cuándo (regla 7). {@link #SUSPENDIDO} es el freno
 * temporal —se quitan los permisos sin cerrar la relación— y por eso tampoco cuenta como vigente.</p>
 *
 * <p>El nombre viaja en mayúsculas porque así lo escriben docs/69 §4 y el {@code CHECK} de la base.</p>
 */
public enum EstadoRol {

    ACTIVO("Activo"),
    SUSPENDIDO("Suspendido"),
    REVOCADO("Revocado");

    private final String etiqueta;

    EstadoRol(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** Solo {@code ACTIVO} concede permisos; suspendido y revocado no (docs/69 §4). */
    public boolean concedePermisos() {
        return this == ACTIVO;
    }

    /** Un rol revocado no se vuelve a tocar: es el estado final (regla 7). */
    public boolean esTerminal() {
        return this == REVOCADO;
    }
}
