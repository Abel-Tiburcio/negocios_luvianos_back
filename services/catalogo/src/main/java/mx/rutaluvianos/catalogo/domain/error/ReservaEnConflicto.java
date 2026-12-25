package mx.rutaluvianos.catalogo.domain.error;

/** El mismo pedido llega con otros artículos, otras cantidades u otra vigencia (409 RESERVA_EN_CONFLICTO; docs/94 RV5). */
public class ReservaEnConflicto extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ReservaEnConflicto() {
        super("Ese pedido ya tiene una reserva distinta");
    }
}
