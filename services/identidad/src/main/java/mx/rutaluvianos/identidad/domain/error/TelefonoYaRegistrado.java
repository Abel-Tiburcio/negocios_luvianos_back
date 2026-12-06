package mx.rutaluvianos.identidad.domain.error;

/** El telefono ya tiene una cuenta. */
public class TelefonoYaRegistrado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public TelefonoYaRegistrado(String mensaje) {
        super(mensaje);
    }
}
