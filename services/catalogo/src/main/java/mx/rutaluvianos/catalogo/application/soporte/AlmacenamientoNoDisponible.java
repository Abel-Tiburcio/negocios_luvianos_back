package mx.rutaluvianos.catalogo.application.soporte;

/** No se pudo escribir o borrar un archivo de foto (disco lleno, error de entrada y salida). El mensaje no trae la ruta. */
public class AlmacenamientoNoDisponible extends ServicioNoDisponible {

    private static final long serialVersionUID = 1L;

    public AlmacenamientoNoDisponible() {
        super("No se pudo guardar el archivo de la foto");
    }
}
