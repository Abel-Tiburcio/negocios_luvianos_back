package mx.rutaluvianos.identidad.domain.error;

/**
 * Ya hay un admin: el comando del primer admin se niega y no cambia nada (decision 135, docs/52 §2,
 * docs/83 A3). Los demas admins se crean desde el panel, no con el comando.
 */
public class PrimerAdminYaExiste extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public static final String MENSAJE =
            "Ya existe un admin: este comando solo crea al primero. Los demás se crean desde el panel";

    public PrimerAdminYaExiste() {
        super(MENSAJE);
    }
}
