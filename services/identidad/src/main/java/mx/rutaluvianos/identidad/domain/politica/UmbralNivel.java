package mx.rutaluvianos.identidad.domain.politica;

import mx.rutaluvianos.identidad.domain.valor.Dinero;
import java.util.Objects;

/**
 * Requisitos de un nivel de confianza: monto comprado, entregas y antiguedad.
 *
 * <p>Los numeros viven en configuracion (docs/29 y 48), no en el codigo: se reciben por
 * parametro. Ver docs/50 seccion 4.</p>
 */
public record UmbralNivel(Dinero montoMinimo, int entregasMinimas, long diasMinimos) {

    public UmbralNivel {
        Objects.requireNonNull(montoMinimo, "El monto mínimo del nivel es obligatorio");
        if (entregasMinimas < 0) {
            throw new IllegalArgumentException("Las entregas mínimas no pueden ser negativas");
        }
        if (diasMinimos < 0) {
            throw new IllegalArgumentException("Los días mínimos no pueden ser negativos");
        }
    }
}
