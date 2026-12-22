package mx.rutaluvianos.identidad.domain.error;

/**
 * La contraseña es la temporal y todavía no se cambió: no hay sesión hasta que se cambie (docs/85 T1).
 *
 * <p>La API no lo lanza (responde con el acceso intermedio de propósito {@code cambio-contrasena});
 * existe para el caso de uso que solo admite una sesión completa ({@code IniciarSesion#ejecutar}), igual
 * que {@link SegundoPasoRequerido}.</p>
 */
public class CambioDeContrasenaRequerido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public static final String MENSAJE = "Tienes que cambiar tu contraseña temporal antes de entrar";

    public CambioDeContrasenaRequerido() {
        super(MENSAJE);
    }
}
