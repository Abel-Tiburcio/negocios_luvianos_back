package mx.rutaluvianos.catalogo.domain.estado;

/**
 * Estados de una reserva de stock (docs/84 §3, docs/94 RV12 a RV16). Nace {@code ACTIVA} y solo sale de ahí una vez:
 * {@code CONSUMIDA} (el pedido se pagó, el stock se descontó) o {@code LIBERADA} (se canceló o venció, las unidades vuelven).
 * Las dos son finales. La base vigila los mismos pasos con un disparador.
 */
public enum EstadoDeReserva {
    ACTIVA,
    CONSUMIDA,
    LIBERADA;

    /** {@code true} si la reserva puede pasar de este estado a {@code otro}: solo {@code ACTIVA} avanza. */
    public boolean puedePasarA(EstadoDeReserva otro) {
        return switch (this) {
            case ACTIVA -> otro == CONSUMIDA || otro == LIBERADA;
            case CONSUMIDA, LIBERADA -> false;
        };
    }
}
