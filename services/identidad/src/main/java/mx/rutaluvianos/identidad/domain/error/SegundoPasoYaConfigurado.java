package mx.rutaluvianos.identidad.domain.error;

/**
 * Se intentó configurar el segundo paso de una cuenta que ya lo tiene activo.
 *
 * <p>Es la defensa contra el atajo obvio: con solo la contraseña (el acceso intermedio) alguien
 * podría registrar <em>su</em> app autenticadora sobre la cuenta de otro y saltarse el segundo paso.
 * Cambiar de método con el segundo paso ya activo exige haberlo pasado.</p>
 */
public class SegundoPasoYaConfigurado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public static final String MENSAJE = "El segundo paso de esta cuenta ya está configurado";

    public SegundoPasoYaConfigurado() {
        super(MENSAJE);
    }
}
