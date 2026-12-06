package mx.rutaluvianos.identidad.domain.error;

/** El codigo ya se canjeo una vez (docs/54 seccion 6.5). */
public class CodigoYaUsado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Mensaje exacto de docs/54 seccion 6.5. */
    public static final String MENSAJE = "Ese código ya se usó. Pide uno nuevo";

    public CodigoYaUsado() {
        super(MENSAJE);
    }
}
