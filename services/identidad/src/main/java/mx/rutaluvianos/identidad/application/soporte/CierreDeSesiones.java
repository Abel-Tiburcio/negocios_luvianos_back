package mx.rutaluvianos.identidad.application.soporte;

import java.time.Instant;
import java.util.List;

import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Cierra las sesiones de una persona cuando cambia su contraseña (decisiones 204, 268 y 269).
 *
 * <p>Son <strong>dos pasos a propósito</strong>: {@link #cerrarEnLaBase} va <em>dentro</em> de la
 * transacción de la operación (si la auditoría falla, las sesiones no se cierran y la contraseña tampoco
 * cambia) y {@link #cortarAccesos} va <em>después</em> del commit (la lista negra de accesos es en
 * memoria y no se puede deshacer: no debe cortarse un acceso por un cambio que se canceló).</p>
 */
public interface CierreDeSesiones {

    /**
     * Revoca en la base los refrescos de las sesiones de la persona y devuelve los {@code sid} de las que
     * seguían vivas (para cortar sus accesos). {@code conservar} es la sesión que sigue abierta, o
     * {@code null} para cerrarlas todas.
     */
    List<SesionId> cerrarEnLaBase(UsuarioId usuarioId, SesionId conservar, Instant ahora);

    /** Mete esos {@code sid} en la lista negra hasta que habría vencido su acceso: el corte es inmediato. */
    void cortarAccesos(List<SesionId> sesiones, Instant ahora);
}
