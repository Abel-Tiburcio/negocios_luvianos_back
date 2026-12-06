package mx.rutaluvianos.identidad.domain.error;

/**
 * El correo o la contrasena no son correctos (docs/55 secciones 2.4 y 5).
 *
 * <p><strong>Regla de seguridad:</strong> es <em>el mismo</em> error para un correo inexistente, una
 * contrasena equivocada y una cuenta dada de baja. Si cada caso tuviera su mensaje, la pantalla de
 * entrada serviria para descubrir quien esta registrado (docs/54 seccion 6.9.9).</p>
 */
public class CredencialesInvalidas extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Mensaje exacto de docs/55 seccion 2.4. */
    public static final String MENSAJE = "El correo o la contraseña no son correctos";

    public CredencialesInvalidas() {
        super(MENSAJE);
    }
}
