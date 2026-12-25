package mx.rutaluvianos.catalogo.domain.error;

/** La reserva ya se liberó (a mano o por caducidad) y se quiere consumir o reservar otra vez con el mismo pedido (409 RESERVA_LIBERADA; docs/94 RV15). */
public class ReservaLiberada extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ReservaLiberada() {
        super("La reserva ya se liberó");
    }
}
