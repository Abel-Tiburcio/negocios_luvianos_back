package mx.rutaluvianos.identidad.domain.error;

/**
 * El enlace es bueno, pero el correo ya tiene cuenta: tiene que iniciar sesión y aceptar desde ahí
 * (decisión 258: el rol no se da solo al abrir el enlace). Solo lo ve quien tiene un enlace válido
 * (llegó a ese correo), así que no revela quién tiene cuenta a un tercero.
 */
public class InvitacionRequiereSesion extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public static final String MENSAJE =
            "Ese correo ya tiene cuenta: inicia sesión y acepta la invitación desde ahí";

    public InvitacionRequiereSesion() {
        super(MENSAJE);
    }
}
