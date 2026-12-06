package mx.rutaluvianos.identidad.domain;

/** El cambio de estado pedido no esta permitido. */
public class TransicionInvalida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public TransicionInvalida(String mensaje) {
        super(mensaje);
    }
}
