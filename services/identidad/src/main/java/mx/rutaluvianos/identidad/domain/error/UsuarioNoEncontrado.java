package mx.rutaluvianos.identidad.domain.error;

/**
 * No existe ninguna cuenta con ese correo o identificador (404).
 *
 * <p>Aparece en las operaciones <strong>sin sesión del afectado</strong> —dar un rol por correo,
 * dar de baja una cuenta—, donde quien pregunta ya está autorizado y necesita saber que el destinatario
 * no existe. En las pantallas públicas (entrar, verificar) la ausencia de cuenta se responde con el
 * error genérico de siempre, para no revelar quién está registrado (docs/55 §2.4).</p>
 */
public class UsuarioNoEncontrado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public static final String MENSAJE = "No hay ninguna cuenta con esos datos";

    public UsuarioNoEncontrado() {
        super(MENSAJE);
    }

    public UsuarioNoEncontrado(String mensaje) {
        super(mensaje);
    }
}
