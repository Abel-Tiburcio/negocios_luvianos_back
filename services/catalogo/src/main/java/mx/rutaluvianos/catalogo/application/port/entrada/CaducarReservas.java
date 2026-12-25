package mx.rutaluvianos.catalogo.application.port.entrada;

import mx.rutaluvianos.catalogo.application.dto.ResumenDeCaducidad;

/**
 * Libera por lotes las reservas {@code ACTIVA} que ya pasaron su hora de vencimiento (docs/84 R9; docs/94 RV10, RV27). Es seguro
 * con varias instancias a la vez: nunca libera dos veces la misma reserva ni deja lo reservado en negativo.
 */
public interface CaducarReservas {

    ResumenDeCaducidad ejecutar();
}
