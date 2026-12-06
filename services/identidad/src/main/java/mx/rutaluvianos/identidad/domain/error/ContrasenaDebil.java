package mx.rutaluvianos.identidad.domain.error;

/** La contrasena no cumple el minimo de 10 caracteres o repite otro dato. */
public class ContrasenaDebil extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ContrasenaDebil(String mensaje) {
        super(mensaje);
    }
}
