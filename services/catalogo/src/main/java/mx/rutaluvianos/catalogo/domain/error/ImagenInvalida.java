package mx.rutaluvianos.catalogo.domain.error;

/**
 * La foto no se puede usar: está vacía, truncada, corrupta o falta el archivo (400; docs/90 F9). El mensaje nunca repite el
 * contenido ni el nombre del archivo.
 */
public class ImagenInvalida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ImagenInvalida(String mensaje) {
        super(mensaje);
    }
}
