package mx.rutaluvianos.catalogo.application.soporte;

/**
 * Raíz de lo que no depende de la persona ni de una regla de negocio y que sale como 503 con un texto fijo: el almacenamiento de
 * las fotos falló o no hay capacidad para decodificar en este momento. No lleva rutas ni detalles internos.
 */
public abstract class ServicioNoDisponible extends RuntimeException {

    private static final long serialVersionUID = 1L;

    protected ServicioNoDisponible(String mensaje) {
        super(mensaje);
    }
}
