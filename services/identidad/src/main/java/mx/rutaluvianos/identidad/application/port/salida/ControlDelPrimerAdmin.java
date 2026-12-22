package mx.rutaluvianos.identidad.application.port.salida;

/**
 * Puerto de salida del comando del primer admin (decision 135, docs/83 A3 y A4): dos preguntas que
 * solo la base puede contestar sin carrera.
 *
 * <p>Las dos exigen una transaccion ya abierta (la de la operacion auditada): el candado vive lo
 * que dura esa transaccion y se suelta solo al confirmarla o revertirla.</p>
 */
public interface ControlDelPrimerAdmin {

    /**
     * Toma el candado exclusivo del primer admin. Una segunda corrida simultanea <strong>espera</strong>
     * aqui hasta que la primera termine; cuando entra, ya ve el admin que dejo la primera (A4).
     */
    void tomarCandado();

    /**
     * ¿Hay ya un admin? Cuenta las asignaciones del rol {@code admin} {@code ACTIVO} o
     * {@code SUSPENDIDO}, sin mirar fechas: un admin suspendido o con vigencia vencida sigue siendo
     * «un admin que existe» y se arregla desde el servidor, no creando otro por la puerta de atras.
     */
    boolean existeAdmin();
}
