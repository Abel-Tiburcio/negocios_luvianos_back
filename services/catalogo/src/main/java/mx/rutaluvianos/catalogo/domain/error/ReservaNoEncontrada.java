package mx.rutaluvianos.catalogo.domain.error;

/** La reserva no existe (404 RESERVA_NO_ENCONTRADA; docs/94 RV17). */
public class ReservaNoEncontrada extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ReservaNoEncontrada() {
        super("Esa reserva no existe");
    }
}
