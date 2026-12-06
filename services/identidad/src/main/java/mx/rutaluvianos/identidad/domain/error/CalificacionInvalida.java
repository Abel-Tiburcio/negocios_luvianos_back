package mx.rutaluvianos.identidad.domain.error;

/** La calificacion interna va de 1 a 5. */
public class CalificacionInvalida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public CalificacionInvalida(String mensaje) {
        super(mensaje);
    }
}
