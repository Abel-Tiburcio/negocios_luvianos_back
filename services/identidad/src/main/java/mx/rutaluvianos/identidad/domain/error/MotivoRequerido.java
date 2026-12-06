package mx.rutaluvianos.identidad.domain.error;

/** Las acciones de suspension y baja exigen motivo. */
public class MotivoRequerido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public MotivoRequerido(String mensaje) {
        super(mensaje);
    }
}
