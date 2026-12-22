package mx.rutaluvianos.identidad.application.dto;

import java.time.Duration;
import java.util.Objects;

/**
 * Un tope de peticiones: como mucho {@code maximo} dentro de cualquier ventana de {@code ventana}.
 *
 * <p>Sus números salen siempre de la configuración ({@code IDENTIDAD_LIMITE_*}, docs/85 R13); aquí solo
 * se exige que tengan sentido para que un valor mal puesto haga fallar el arranque y no deje el límite
 * apagado sin avisar.</p>
 */
public record TopeDeTasa(int maximo, Duration ventana) {

    public TopeDeTasa {
        Objects.requireNonNull(ventana, "La ventana del tope es obligatoria");
        if (maximo <= 0) {
            throw new IllegalArgumentException(
                    "El máximo de un tope de peticiones tiene que ser mayor que cero: %d".formatted(maximo));
        }
        if (ventana.isZero() || ventana.isNegative()) {
            throw new IllegalArgumentException(
                    "La ventana de un tope de peticiones tiene que ser mayor que cero: %s".formatted(ventana));
        }
    }
}
