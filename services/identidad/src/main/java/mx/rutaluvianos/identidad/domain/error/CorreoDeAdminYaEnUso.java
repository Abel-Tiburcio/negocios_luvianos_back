package mx.rutaluvianos.identidad.domain.error;

/**
 * El correo del primer admin ya pertenece a una cuenta (decision 259, docs/83 A5): el comando no
 * convierte cuentas existentes en admin, se niega y pide otro correo.
 *
 * <p>A diferencia del registro publico, aqui el mensaje <strong>si</strong> dice que el correo esta
 * en uso: quien corre el comando es el dueño, con acceso al servidor, y no hay nada que ocultar.</p>
 */
public class CorreoDeAdminYaEnUso extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public static final String MENSAJE =
            "Ese correo ya pertenece a una cuenta: el comando no convierte cuentas en admin; usa otro correo";

    public CorreoDeAdminYaEnUso() {
        super(MENSAJE);
    }
}
