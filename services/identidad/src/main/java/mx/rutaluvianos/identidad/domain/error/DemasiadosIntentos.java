package mx.rutaluvianos.identidad.domain.error;

import java.time.Duration;
import java.util.Objects;

/**
 * Se intento entrar demasiadas veces en poco tiempo (docs/55 seccion 3, decision 105).
 *
 * <p>El texto va <strong>fijo</strong> dentro de la clase. El tiempo de espera viaja aparte, en
 * {@link #espera()}, para que el adaptador HTTP pueda avisar cuando se libera el acceso sin
 * reescribir el mensaje que ve la persona. {@link #requiereCaptcha()} distingue el bloqueo de una
 * hora (10 fallos) del de quince minutos (5 fallos): el segundo exige captcha ademas de esperar.</p>
 */
public class DemasiadosIntentos extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Mensaje exacto de docs/55 seccion 2.4. */
    public static final String MENSAJE = "Intentaste muchas veces. Espera un momento";

    /** Cuanto dura la pausa que impuso la politica. */
    private final Duration espera;

    /** Si ademas de esperar hay que resolver un captcha (10 fallos, docs/55 seccion 3). */
    private final boolean requiereCaptcha;

    public DemasiadosIntentos(Duration espera, boolean requiereCaptcha) {
        super(MENSAJE);
        this.espera = Objects.requireNonNull(espera, "El tiempo de espera es obligatorio");
        this.requiereCaptcha = requiereCaptcha;
    }

    public Duration espera() {
        return espera;
    }

    public boolean requiereCaptcha() {
        return requiereCaptcha;
    }

    @Override
    public String toString() {
        return "DemasiadosIntentos[" + MENSAJE + ", espera=" + espera
                + ", captcha=" + requiereCaptcha + "]";
    }
}
