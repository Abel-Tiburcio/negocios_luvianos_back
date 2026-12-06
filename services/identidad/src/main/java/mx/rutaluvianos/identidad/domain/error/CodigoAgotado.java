package mx.rutaluvianos.identidad.domain.error;

/** Se agotaron los 5 intentos del codigo (docs/54 seccion 6.5). */
public class CodigoAgotado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Mensaje exacto de docs/54 seccion 6.5. */
    public static final String MENSAJE = "Hiciste demasiados intentos. Pide un código nuevo";

    public CodigoAgotado() {
        super(MENSAJE);
    }
}
