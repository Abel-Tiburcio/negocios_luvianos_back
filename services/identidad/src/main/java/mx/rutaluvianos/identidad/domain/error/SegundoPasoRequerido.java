package mx.rutaluvianos.identidad.domain.error;

/**
 * La cuenta necesita el segundo paso y todavía no lo ha completado (403).
 *
 * <p>Se lanza cuando alguien intenta saltarse el segundo paso por una puerta que no lo sirve (por
 * ejemplo, abrir sesión completa por el caso de uso que no sabe de desafíos).</p>
 */
public class SegundoPasoRequerido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public static final String MENSAJE = "Falta el segundo paso para entrar con esta cuenta";

    public SegundoPasoRequerido() {
        super(MENSAJE);
    }
}
