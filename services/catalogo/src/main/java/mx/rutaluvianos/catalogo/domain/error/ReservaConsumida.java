package mx.rutaluvianos.catalogo.domain.error;

/** La reserva ya se consumió y se quiere liberar (409 RESERVA_CONSUMIDA; docs/94 RV14). */
public class ReservaConsumida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ReservaConsumida() {
        super("La reserva ya se consumió: un pedido pagado no se libera");
    }
}
