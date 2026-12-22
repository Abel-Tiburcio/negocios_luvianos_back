package mx.rutaluvianos.identidad.application.dto;

import java.util.List;
import java.util.Objects;

/**
 * Lo que se le entrega UNA SOLA VEZ a quien configura la app autenticadora (docs/83 S5): el secreto
 * (para el QR), el enlace {@code otpauth://} equivalente y los códigos de recuperación en claro.
 *
 * <p>Ni el secreto ni los códigos se pueden volver a ver: en la base solo queda el secreto cifrado y el
 * hash de cada código. Por eso {@link #toString()} no imprime nada de esto (S: nada sensible en logs).</p>
 */
public record ConfiguracionDeApp(String secreto, String enlace, List<String> codigosDeRecuperacion) {

    public ConfiguracionDeApp {
        Objects.requireNonNull(secreto, "El secreto es obligatorio");
        Objects.requireNonNull(enlace, "El enlace es obligatorio");
        codigosDeRecuperacion = List.copyOf(codigosDeRecuperacion);
    }

    @Override
    public String toString() {
        return "ConfiguracionDeApp[%d códigos, secreto oculto]".formatted(codigosDeRecuperacion.size());
    }
}
