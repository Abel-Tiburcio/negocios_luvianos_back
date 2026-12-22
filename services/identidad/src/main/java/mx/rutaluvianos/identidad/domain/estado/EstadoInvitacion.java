package mx.rutaluvianos.identidad.domain.estado;

/**
 * Estados de una invitación (docs/83 §4, decisiones 218 y 257).
 *
 * <p>Solo {@link #PENDIENTE} se puede aceptar. Las otras tres son finales: una invitación aceptada,
 * anulada o vencida no vuelve a valer, y para invitar otra vez se crea una nueva.</p>
 */
public enum EstadoInvitacion {

    PENDIENTE("Pendiente"),
    ACEPTADA("Aceptada"),
    ANULADA("Anulada"),
    VENCIDA("Vencida");

    private final String etiqueta;

    EstadoInvitacion(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** Las tres que ya no se pueden aceptar ni anular. */
    public boolean esFinal() {
        return this != PENDIENTE;
    }
}
