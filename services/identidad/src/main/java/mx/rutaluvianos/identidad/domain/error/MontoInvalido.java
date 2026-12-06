package mx.rutaluvianos.identidad.domain.error;

/** Un monto de dinero llego fuera de rango. */
public class MontoInvalido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public MontoInvalido(String mensaje) {
        super(mensaje);
    }
}
