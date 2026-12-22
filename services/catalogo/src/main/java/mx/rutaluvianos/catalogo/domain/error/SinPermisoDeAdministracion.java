package mx.rutaluvianos.catalogo.domain.error;

/** La persona no es administradora de la plataforma (403). */
public class SinPermisoDeAdministracion extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public static final String MENSAJE = "No tienes permiso para administrar el catálogo";

    public SinPermisoDeAdministracion() {
        super(MENSAJE);
    }
}
