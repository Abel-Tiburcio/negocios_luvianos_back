package mx.rutaluvianos.identidad.application.port;

import java.time.Instant;

/**
 * Puerto de salida para contar los intentos de entrada (docs/55 seccion 4, tabla
 * {@code intento_login} de docs/39 seccion 4.1 bis).
 *
 * <p>Se cuenta por <strong>correo + IP</strong>: si se contara por usuario, cualquiera podria
 * bloquear la cuenta de otra persona (docs/55 seccion 3). No es auditoria: los registros de mas de
 * 24 h se borran con la limpieza diaria.</p>
 */
public interface RepositorioIntentosLogin {

    void registrar(String correo, String ip, boolean exito, Instant ahora);

    /**
     * Fallos de ese correo desde {@code desde} que ocurrieron <strong>despues del ultimo intento
     * exitoso</strong>: asi una entrada buena no arrastra los fallos viejos (docs/55 seccion 5,
     * paso 6).
     */
    int contarFallidos(String correo, Instant desde);
}
