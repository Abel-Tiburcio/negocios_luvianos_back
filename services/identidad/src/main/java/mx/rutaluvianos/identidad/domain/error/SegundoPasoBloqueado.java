package mx.rutaluvianos.identidad.domain.error;

import java.time.Duration;
import java.util.Objects;

/**
 * El segundo paso de esa cuenta está bloqueado por demasiados códigos incorrectos (decisión 256).
 *
 * <p>Se responde 429 con el tiempo que falta. La persona ya demostró su contraseña, así que decirle
 * que espere no revela nada que no sepa. Mientras dure el bloqueo <strong>ni el código correcto
 * sirve</strong>: si sirviera, seguir adivinando valdría la pena.</p>
 */
public class SegundoPasoBloqueado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public static final String MENSAJE =
            "Demasiados códigos incorrectos. Espera un momento antes de intentar de nuevo";

    private final Duration espera;

    public SegundoPasoBloqueado(Duration espera) {
        super(MENSAJE);
        this.espera = Objects.requireNonNull(espera, "El tiempo de espera es obligatorio");
    }

    public Duration espera() {
        return espera;
    }
}
