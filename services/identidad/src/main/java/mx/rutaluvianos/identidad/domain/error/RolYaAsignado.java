package mx.rutaluvianos.identidad.domain.error;

/**
 * La persona ya tiene ese rol {@code ACTIVO} en ese mismo ámbito (docs/69 §6, regla 6).
 *
 * <p>La base lo impide con el índice único parcial {@code uq_usuario_rol_vigente}; el agregado lo
 * detecta antes con {@code exigirQueNoChoqueCon(...)} para responder un conflicto de negocio en vez
 * de una violación de integridad.</p>
 */
public class RolYaAsignado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public RolYaAsignado(String mensaje) {
        super(mensaje);
    }
}
