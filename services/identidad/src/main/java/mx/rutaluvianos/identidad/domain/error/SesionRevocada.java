package mx.rutaluvianos.identidad.domain.error;


/**
 * La sesion ya se habia cerrado (docs/55 seccion 2.3).
 *
 * <p>El agregado la lanza al intentar revocar dos veces o al exigir vigencia de una sesion cerrada.
 * {@code CerrarSesion} la convierte en una salida neutra: cerrar dos veces no es un fallo
 * (docs/55 seccion 6). Mensaje fijo de docs/55 seccion 2.4.</p>
 */
public class SesionRevocada extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Mensaje exacto de docs/55 seccion 2.4. */
    public static final String MENSAJE = "Tu sesión se cerró. Vuelve a entrar";

    public SesionRevocada() {
        super(MENSAJE);
    }
}
