package mx.rutaluvianos.identidad.domain.error;

/** El codigo llego despues de su fecha de vencimiento (docs/54 seccion 6.5). */
public class CodigoVencido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Mensaje exacto de docs/54 seccion 6.5. */
    public static final String MENSAJE = "El código ya venció. Pide uno nuevo";

    public CodigoVencido() {
        super(MENSAJE);
    }
}
