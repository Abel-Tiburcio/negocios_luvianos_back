package mx.rutaluvianos.identidad.domain.error;

/**
 * El rol y su ámbito no cuadran: un rol de negocio sin negocio, o uno que no lo es con negocio
 * (docs/69 §6, regla 5).
 *
 * <p>La base lo repite en {@code chk_usuario_rol_ambito}; aquí se detecta antes de intentar guardar
 * para que la persona reciba un mensaje y no un error de integridad.</p>
 */
public class AmbitoInvalido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public AmbitoInvalido(String mensaje) {
        super(mensaje);
    }
}
