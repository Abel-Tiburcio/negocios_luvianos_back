package mx.rutaluvianos.identidad.domain.error;

/**
 * Quien tiene la sesión abierta escribió mal su contraseña actual al querer cambiarla (docs/85 W2).
 *
 * <p>No es {@link CredencialesInvalidas}: ese es un 401 («no sé quién eres») y aquí la persona ya está
 * autenticada, así que un 401 haría creer a la app que su sesión murió. Es un 403 con un solo texto,
 * siempre el mismo.</p>
 */
public class ContrasenaActualIncorrecta extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public static final String MENSAJE = "La contraseña actual no es correcta";

    public ContrasenaActualIncorrecta() {
        super(MENSAJE);
    }
}
