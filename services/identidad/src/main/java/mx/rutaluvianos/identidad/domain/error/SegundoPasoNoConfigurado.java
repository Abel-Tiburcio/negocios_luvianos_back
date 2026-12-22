package mx.rutaluvianos.identidad.domain.error;

/**
 * Se pidió verificar el segundo paso de una cuenta que todavía no eligió método (409).
 *
 * <p>La persona debe configurarlo primero (app autenticadora o código por correo).</p>
 */
public class SegundoPasoNoConfigurado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public static final String MENSAJE = "Configura primero tu segundo paso";

    public SegundoPasoNoConfigurado() {
        super(MENSAJE);
    }
}
