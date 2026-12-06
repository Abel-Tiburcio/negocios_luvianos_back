package mx.rutaluvianos.identidad.domain.error;

/** La categoria restringida exige fecha de nacimiento. */
public class FechaNacimientoRequerida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public FechaNacimientoRequerida(String mensaje) {
        super(mensaje);
    }
}
