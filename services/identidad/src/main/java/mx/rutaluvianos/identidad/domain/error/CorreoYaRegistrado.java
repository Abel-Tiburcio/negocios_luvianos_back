package mx.rutaluvianos.identidad.domain.error;

/** El correo ya tiene cuenta (se responde con mensaje generico). */
public class CorreoYaRegistrado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public CorreoYaRegistrado(String mensaje) {
        super(mensaje);
    }
}
