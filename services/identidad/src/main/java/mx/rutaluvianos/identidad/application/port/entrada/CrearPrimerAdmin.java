package mx.rutaluvianos.identidad.application.port.entrada;

import mx.rutaluvianos.identidad.application.dto.OrigenDelComando;
import mx.rutaluvianos.identidad.application.dto.PrimerAdminCreado;
import mx.rutaluvianos.identidad.application.dto.SolicitudDePrimerAdmin;

/**
 * Caso de uso de entrada: crear al <strong>primer</strong> admin de la plataforma (decisiones 135 y
 * 259, docs/52 §2, docs/83 cambio A).
 *
 * <p>Solo lo llama el comando de consola {@code crear-admin}, que corre en el servidor. <strong>No
 * hay ninguna ruta HTTP que lo invoque</strong> (docs/83 A8): el admin no tiene registro publico.</p>
 */
public interface CrearPrimerAdmin {

    /**
     * Crea la cuenta {@code ACTIVO} con correo y telefono ya verificados y el rol {@code admin}, con una
     * contraseña temporal; todo junto con su auditoria, en una sola transaccion.
     *
     * @throws mx.rutaluvianos.identidad.domain.error.PrimerAdminYaExiste si ya hay un admin
     * @throws mx.rutaluvianos.identidad.domain.error.CorreoDeAdminYaEnUso si el correo es de una cuenta
     * @throws mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado si el telefono es de una cuenta
     * @throws mx.rutaluvianos.identidad.application.soporte.AuditoriaNoRegistrada si no se pudo auditar
     *         (no queda nada creado)
     */
    PrimerAdminCreado ejecutar(SolicitudDePrimerAdmin solicitud, OrigenDelComando origen);
}
