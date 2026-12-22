package mx.rutaluvianos.identidad.domain.estado;

/**
 * En qué punto está el segundo paso de una cuenta.
 *
 * <ul>
 *   <li>{@link #PENDIENTE}: la persona eligió método pero todavía no demostró que funciona (no escribió
 *       un código bueno). No cuenta como configurado: puede volver a empezar.</li>
 *   <li>{@link #ACTIVO}: ya demostró un código. Desde aquí solo se cambia con el segundo paso pasado.</li>
 * </ul>
 */
public enum EstadoDelSegundoPaso {
    PENDIENTE,
    ACTIVO
}
