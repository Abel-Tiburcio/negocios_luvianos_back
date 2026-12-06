package mx.rutaluvianos.identidad.domain.error;

/** El correo no tiene un formato valido. */
public class CorreoInvalido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public CorreoInvalido(String mensaje) {
        super(mensaje);
    }
}
