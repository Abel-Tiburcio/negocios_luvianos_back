package mx.rutaluvianos.catalogo.application.port.salida;

import mx.rutaluvianos.catalogo.application.soporte.AuditoriaNoRegistrada;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;

/**
 * Puerto de salida para dejar rastro de una operación sensible (decisión 261: cada servicio con su
 * propia tabla de auditoría y el mismo formato).
 *
 * <p>Solo sabe <strong>agregar</strong>. <strong>Si no se puede escribir, lanza
 * {@link AuditoriaNoRegistrada}</strong>: nunca se traga el error, para que la operación se cancele
 * («nadie actúa sin dejar rastro»). Debe correr dentro de la transacción de la operación; use
 * {@link mx.rutaluvianos.catalogo.application.soporte.OperacionAuditada}, que lo garantiza.</p>
 */
public interface RegistroDeAuditoria {

    /**
     * @param evento lo que se registra; ya viene sin secretos
     * @throws AuditoriaNoRegistrada si la fila no se pudo escribir
     */
    void registrar(EventoDeAuditoria evento);
}
