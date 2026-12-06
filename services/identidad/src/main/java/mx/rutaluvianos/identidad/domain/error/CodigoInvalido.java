package mx.rutaluvianos.identidad.domain.error;

/**
 * El codigo no coincide, viene nulo o su tipo es nulo (docs/54 seccion 6.5).
 *
 * <p>Tambien es la respuesta cuando el correo o el telefono no existen: el mensaje es el mismo
 * para no revelar quien esta registrado (docs/54 seccion 3, CU-02). Por eso el texto va fijo
 * aqui y no lo escribe cada caso de uso.</p>
 */
public class CodigoInvalido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Mensaje exacto de docs/54 seccion 6.5. */
    public static final String MENSAJE = "El código no es válido. Revisa e intenta de nuevo";

    public CodigoInvalido() {
        super(MENSAJE);
    }
}
