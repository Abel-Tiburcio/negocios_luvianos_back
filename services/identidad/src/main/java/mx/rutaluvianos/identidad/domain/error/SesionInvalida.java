package mx.rutaluvianos.identidad.domain.error;

/**
 * La sesion no se puede abrir ni reconstruir: falta el hash del token o el usuario, o los datos
 * guardados no tienen sentido (docs/55 seccion 2.3).
 *
 * <p>El texto va <strong>fijo</strong> dentro de la clase, igual que en {@link CodigoInvalido}: la
 * pantalla no debe cambiar el mensaje de un caso de uso a otro (docs/55 seccion 2.4).</p>
 */
public class SesionInvalida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Mensaje exacto de docs/55 seccion 2.4. */
    public static final String MENSAJE = "No pudimos abrir tu sesión. Intenta de nuevo";

    public SesionInvalida() {
        super(MENSAJE);
    }
}
