package mx.rutaluvianos.catalogo.domain.error;

import java.time.Instant;

/**
 * Se quiere consumir una reserva que ya pasó de su hora de vencimiento, aunque la tarea de caducidad todavía no la haya liberado
 * (409 RESERVA_VENCIDA; docs/94 RV11). Dice la hora en que venció (ISO-8601 UTC): es un dato de quien la pidió.
 */
public class ReservaVencida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ReservaVencida(Instant expiraEn) {
        super("La reserva venció el %s".formatted(expiraEn));
    }
}
