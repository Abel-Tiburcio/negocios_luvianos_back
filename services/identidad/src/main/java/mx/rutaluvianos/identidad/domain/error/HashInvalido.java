package mx.rutaluvianos.identidad.domain.error;

/** La contrasena debe guardarse siempre cifrada. */
public class HashInvalido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public HashInvalido(String mensaje) {
        super(mensaje);
    }
}
