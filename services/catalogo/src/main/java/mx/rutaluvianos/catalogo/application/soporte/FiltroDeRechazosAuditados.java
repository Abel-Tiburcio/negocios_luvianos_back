package mx.rutaluvianos.catalogo.application.soporte;

import java.util.UUID;

/**
 * Decide si un rechazo se anota en la auditoría (que es inmutable): cualquier cuenta puede provocar rechazos a
 * voluntad, así que un mismo rechazo (usuario, acción, motivo) se anota una vez por ventana y cada usuario tiene un
 * máximo por ventana. Los que no caben solo se cuentan.
 */
public interface FiltroDeRechazosAuditados {

    /** {@code true} si este rechazo debe escribirse; si no, lo cuenta como no anotado. */
    boolean anotar(UUID usuario, String accion, String motivo);

    /** Cuántos rechazos no se anotaron por repetirse o por pasar el tope. */
    long sinAnotar();
}
