package mx.rutaluvianos.identidad.domain.error;

/** La cuenta todavia no puede operar porque falta verificacion. */
public class UsuarioNoActivo extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public UsuarioNoActivo(String mensaje) {
        super(mensaje);
    }
}
