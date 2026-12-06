package mx.rutaluvianos.identidad.domain.error;

/** El telefono no tiene 10 digitos nacionales. */
public class TelefonoInvalido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public TelefonoInvalido(String mensaje) {
        super(mensaje);
    }
}
