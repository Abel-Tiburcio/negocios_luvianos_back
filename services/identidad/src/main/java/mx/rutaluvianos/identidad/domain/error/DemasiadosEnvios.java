package mx.rutaluvianos.identidad.domain.error;

import java.time.Duration;
import java.util.Objects;

/**
 * Se pidieron demasiados codigos en poco tiempo (docs/54 secciones 6.9.3 y 6.9.4).
 *
 * <p>El texto va <strong>fijo</strong> dentro de la clase: la pantalla no debe cambiar el
 * mensaje de un caso de uso a otro. El tiempo de espera viaja aparte, en {@link #espera()},
 * para que el adaptador HTTP pueda mandar un aviso ("espera 12 minutos" o la cabecera de
 * reintento) sin reescribir el mensaje que ve la persona.</p>
 */
public class DemasiadosEnvios extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Mensaje exacto de docs/54 seccion 6.9.4. */
    public static final String MENSAJE = "Pediste muchos códigos. Espera un momento e intenta de nuevo";

    /** Cuanto tarda en liberarse un lugar de la ventana que se lleno (1 h o 24 h). */
    private final Duration espera;

    public DemasiadosEnvios(Duration espera) {
        super(MENSAJE);
        this.espera = Objects.requireNonNull(espera, "El tiempo de espera es obligatorio");
    }

    /** Espera maxima antes de poder pedir otro codigo. */
    public Duration espera() {
        return espera;
    }

    @Override
    public String toString() {
        return "DemasiadosEnvios[" + MENSAJE + ", espera=" + espera + "]";
    }
}
