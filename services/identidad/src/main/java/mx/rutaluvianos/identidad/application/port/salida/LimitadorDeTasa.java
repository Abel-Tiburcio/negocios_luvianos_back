package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Duration;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.TopeDeTasa;

/**
 * Puerto de salida del límite de tasa (decisiones 271 a 274, docs/85 §5): cuenta peticiones por llave
 * (una IP, un correo, quien invita) dentro de una ventana deslizante y dice si caben.
 *
 * <p>Cada llamada a {@link #intentar} <strong>cuenta</strong> la petición si cabe; una petición negada
 * no se cuenta (quien insiste no alarga su propia espera). La llave es un texto opaco: el que llama le
 * pone su prefijo para que una IP nunca choque con un correo.</p>
 *
 * <p>Hoy lo implementa un adaptador en memoria con las llaves acotadas (R9). Con más de una instancia
 * cada proceso tendría su propio contador: entonces pasa a Redis, igual que la lista negra de sesiones
 * (deuda anotada en docs/71 §5).</p>
 */
public interface LimitadorDeTasa {

    /**
     * Intenta gastar un cupo de {@code llave} bajo ese {@code tope}.
     *
     * @return {@link Decision#aceptar()} si la petición cabe (y ya quedó contada), o
     *         {@link Decision#rechazar(Duration)} con lo que falta para que se libere un cupo
     */
    Decision intentar(String llave, TopeDeTasa tope);

    /** Respuesta del límite: cabe o no, y si no, cuánto esperar. */
    record Decision(boolean permitida, Duration esperar) {

        private static final Decision SI = new Decision(true, Duration.ZERO);

        public Decision {
            Objects.requireNonNull(esperar, "La espera es obligatoria");
        }

        public static Decision aceptar() {
            return SI;
        }

        public static Decision rechazar(Duration esperar) {
            return new Decision(false, esperar);
        }
    }
}
