package mx.rutaluvianos.identidad.domain.politica;

import java.time.Duration;

import mx.rutaluvianos.identidad.domain.error.DemasiadosIntentos;

/**
 * Politica: cuantos intentos fallidos de entrada se toleran antes de frenar a quien prueba
 * contrasenas (docs/55 seccion 3, decision 105).
 *
 * <p>Vive en el dominio porque un limite <strong>es</strong> una regla de negocio: el caso de uso
 * solo pregunta "puede intentar?" y obedece, igual que con {@link LimiteDeEnvios}. Los numeros
 * quedan en un solo lugar para poder cambiarlos sin tocar el login.</p>
 *
 * <p>Se cuenta <strong>por correo</strong> (no por usuario): si se contara por usuario, un atacante
 * podria bloquear la cuenta de otra persona a proposito (docs/55 seccion 3). Las ventanas las mide
 * quien llama, con las constantes de esta clase; aqui no se lee el reloj del sistema.</p>
 */
public final class LimiteDeIntentos {

    /** Fallos acumulados que imponen una pausa de 15 minutos (docs/55 seccion 3). */
    public static final int FALLOS_PARA_PAUSA = 5;

    /** Fallos acumulados que imponen una hora de pausa mas captcha (docs/55 seccion 3). */
    public static final int FALLOS_PARA_CAPTCHA = 10;

    /** Duracion de la pausa corta: 15 minutos. */
    public static final Duration PAUSA = Duration.ofMinutes(15);

    /** Duracion de la pausa larga: 1 hora. */
    public static final Duration PAUSA_LARGA = Duration.ofHours(1);

    private LimiteDeIntentos() {
        // Solo constantes y una regla: no se instancia.
    }

    /**
     * Dice si se puede intentar entrar.
     *
     * @param fallosEn15Min fallos de ese correo en los ultimos 15 minutos
     * @param fallosEn1Hora fallos de ese correo en la ultima hora
     * @return {@code true} si todavia puede intentar
     * @throws DemasiadosIntentos si ya acumulo 5 fallos (pausa de 15 min) o 10 (una hora y
     *     captcha). La espera larga se avisa primero: ya incluye a la corta.
     */
    public static boolean puedeIntentar(int fallosEn15Min, int fallosEn1Hora) {
        if (fallosEn15Min < 0 || fallosEn1Hora < 0) {
            throw new IllegalArgumentException("Los intentos contados no pueden ser negativos");
        }
        if (fallosEn1Hora >= FALLOS_PARA_CAPTCHA) {
            throw new DemasiadosIntentos(PAUSA_LARGA, true);
        }
        if (fallosEn15Min >= FALLOS_PARA_PAUSA) {
            throw new DemasiadosIntentos(PAUSA, false);
        }
        return true;
    }
}
