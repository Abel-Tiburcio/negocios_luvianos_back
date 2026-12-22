package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Duration;

import mx.rutaluvianos.identidad.domain.valor.Correo;

/**
 * Puerto de salida para avisar por correo de algo de seguridad de la cuenta (decisión 256: «se avisa
 * por correo» al bloquear el segundo paso).
 *
 * <p>No lleva códigos ni secretos: solo dice <em>qué pasó</em>. El envío queda fuera de cualquier
 * transacción: un correo no se puede deshacer.</p>
 */
public interface AvisadorDeSeguridad {

    /** Avisa que el segundo paso se bloqueó por códigos incorrectos durante {@code duracion}. */
    void avisarBloqueoDelSegundoPaso(Correo destino, Duration duracion);

    /**
     * Avisa que la contraseña de la cuenta cambió (restablecer, cambiar con sesión o cambio forzoso;
     * docs/85 C8, W7). Si quien lee no fue quien la cambió, sabe que debe recuperar la cuenta. Nunca
     * lleva la contraseña.
     */
    void avisarCambioDeContrasena(Correo destino);
}
