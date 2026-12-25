package mx.rutaluvianos.catalogo.domain.error;

/**
 * La foto pesa o mide más de lo permitido: más de 5 MB, más de 8,000 px de lado o más de 40 megapíxeles (413; docs/90 F2 y F8).
 * Se decide antes de decodificar los píxeles.
 */
public class ImagenDemasiadoGrande extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ImagenDemasiadoGrande(String mensaje) {
        super(mensaje);
    }
}
