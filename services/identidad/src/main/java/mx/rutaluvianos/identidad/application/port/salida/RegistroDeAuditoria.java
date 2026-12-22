package mx.rutaluvianos.identidad.application.port.salida;

import mx.rutaluvianos.identidad.application.soporte.AuditoriaNoRegistrada;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;

/**
 * Puerto de salida para dejar rastro de una operacion sensible (decisiones 253 y 254).
 *
 * <p>Solo sabe <strong>agregar</strong>: no hay metodo para leer, cambiar ni borrar. La tabla
 * tampoco lo permite (docs/39 seccion 4.10, sin {@code UPDATE} ni {@code DELETE}).</p>
 *
 * <p><strong>Si no se puede escribir, lanza {@link AuditoriaNoRegistrada}.</strong> Nunca se
 * traga el error: quien llama debe dejar que la excepcion cancele la operacion (decision 254,
 * «nadie actua sin dejar rastro»). Para que la cancelacion sea real, el registro debe correr
 * <em>dentro de la misma transaccion</em> que la operacion; use
 * {@link mx.rutaluvianos.identidad.application.soporte.OperacionAuditada}, que lo garantiza.</p>
 */
public interface RegistroDeAuditoria {

    /**
     * Agrega una fila de auditoria.
     *
     * @param evento lo que se registra; ya viene sin secretos
     * @throws AuditoriaNoRegistrada si la fila no se pudo escribir
     */
    void registrar(EventoDeAuditoria evento);
}
