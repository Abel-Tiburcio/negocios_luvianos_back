package mx.rutaluvianos.catalogo.application.soporte;

/** La librería que codifica WebP no está disponible (no cargó la parte nativa): 503 con texto fijo, sin rutas ni detalles. */
public class CodificadorNoDisponible extends ServicioNoDisponible {

    private static final long serialVersionUID = 1L;

    public CodificadorNoDisponible() {
        super("No se pudo procesar la foto en este momento");
    }
}
