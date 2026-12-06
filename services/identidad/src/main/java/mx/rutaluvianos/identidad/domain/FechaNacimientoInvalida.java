package mx.rutaluvianos.identidad.domain;

/** La fecha de nacimiento no puede estar en el futuro. */
public class FechaNacimientoInvalida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public FechaNacimientoInvalida(String mensaje) {
        super(mensaje);
    }
}
