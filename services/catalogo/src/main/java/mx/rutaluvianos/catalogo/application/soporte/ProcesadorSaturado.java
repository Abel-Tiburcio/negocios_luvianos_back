package mx.rutaluvianos.catalogo.application.soporte;

/** Hay demasiadas fotos decodificándose a la vez y esta no alcanzó turno a tiempo: se pide intentar de nuevo (503). */
public class ProcesadorSaturado extends ServicioNoDisponible {

    private static final long serialVersionUID = 1L;

    public ProcesadorSaturado() {
        super("El servidor está procesando muchas fotos: intenta de nuevo en un momento");
    }
}
