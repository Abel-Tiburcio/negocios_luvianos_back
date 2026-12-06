package mx.rutaluvianos.identidad.domain.error;

/**
 * La sesion ya paso su fecha de vencimiento: el token deja de servir (docs/55 seccion 2.3).
 *
 * <p>Vencer no es lo mismo que cerrarse: una sesion vencida sigue sin revocar, pero ya no
 * autentica. El mensaje es fijo (docs/55 seccion 2.4).</p>
 */
public class SesionVencida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Mensaje exacto de docs/55 seccion 2.4. */
    public static final String MENSAJE = "Tu sesión venció. Vuelve a entrar";

    public SesionVencida() {
        super(MENSAJE);
    }
}
