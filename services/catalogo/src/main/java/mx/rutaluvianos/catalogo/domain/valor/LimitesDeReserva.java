package mx.rutaluvianos.catalogo.domain.valor;

import java.time.Duration;

/**
 * Los números de las reservas (docs/94 §3). Ninguno está en el código: salen de la configuración
 * ({@code rutaluvianos.reservas.*}).
 *
 * @param vigenciaPorDefecto cuánto dura una reserva si quien llama no pide otra cosa (15 minutos, docs/84 R9)
 * @param vigenciaMaxima     lo más que puede pedir quien llama con {@code minutos} (30 minutos, decisión 3 de docs/94)
 * @param maxRenglones       renglones por llamada (50)
 * @param maxCantidad        unidades por renglón (10,000)
 */
public record LimitesDeReserva(Duration vigenciaPorDefecto, Duration vigenciaMaxima, int maxRenglones, int maxCantidad) {

    public LimitesDeReserva {
        if (vigenciaPorDefecto == null || vigenciaPorDefecto.isZero() || vigenciaPorDefecto.isNegative()) {
            throw new IllegalArgumentException("La vigencia por defecto es mayor a cero");
        }
        if (vigenciaMaxima == null || vigenciaMaxima.compareTo(vigenciaPorDefecto) < 0) {
            throw new IllegalArgumentException("La vigencia maxima no es menor que la vigencia por defecto");
        }
        if (maxRenglones < 1 || maxCantidad < 1) {
            throw new IllegalArgumentException("Los topes de renglones y de cantidad son al menos 1");
        }
    }
}
