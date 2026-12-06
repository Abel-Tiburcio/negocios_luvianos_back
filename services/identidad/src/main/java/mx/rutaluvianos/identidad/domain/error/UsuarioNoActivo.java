package mx.rutaluvianos.identidad.domain.error;

/** La cuenta todavia no puede operar porque falta verificacion. */
public class UsuarioNoActivo extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Texto para una cuenta bloqueada o dada de baja que intenta verificar (docs/54 CU-02). */
    public static final String MENSAJE_VERIFICACION =
            "Tu cuenta no puede verificar datos. Escríbenos a soporte";

    public UsuarioNoActivo(String mensaje) {
        super(mensaje);
    }
}
