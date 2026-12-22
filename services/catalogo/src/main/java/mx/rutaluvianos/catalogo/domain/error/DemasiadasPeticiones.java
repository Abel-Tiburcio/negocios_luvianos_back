package mx.rutaluvianos.catalogo.domain.error;

import java.time.Duration;
import java.util.Objects;

/**
 * Se pasó un tope de peticiones (límite de tasa): por IP o por usuario.
 *
 * <p>El texto va <strong>fijo</strong> y genérico a propósito: no dice la IP, ni el tope, ni cuál de los límites
 * fue. La espera viaja aparte, solo para la cabecera {@code Retry-After}. Un 429 <strong>no se audita</strong>:
 * el registro de auditoría no se puede borrar y cualquiera con una cuenta podría inflarlo.</p>
 */
public class DemasiadasPeticiones extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** El único texto que ve quien se pasó del tope: sin datos de la cuenta, de la IP ni del límite. */
    public static final String MENSAJE = "Hay demasiadas peticiones. Espera un momento e intenta de nuevo";

    /** Cuánto falta para que se libere el cupo (para {@code Retry-After}). */
    private final transient Duration espera;

    public DemasiadasPeticiones(Duration espera) {
        super(MENSAJE);
        this.espera = Objects.requireNonNull(espera, "El tiempo de espera es obligatorio");
    }

    public Duration espera() {
        return espera;
    }
}
