package mx.rutaluvianos.identidad.application.port.salida;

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
     *
     * <p><strong>La IP es parte del filtro</strong> (docs/55 secciones 3 y 4): si se contara solo
     * por correo, un atacante desde otra IP frenaria a la persona legitima. Una IP nula o vacia es
     * un filtro valido: significa "no filtres por IP" y se cuenta solo por correo, como hace la
     * limpieza y cualquier consulta sin origen conocido.</p>
     */
    int contarFallidos(String correo, String ip, Instant desde);
}
