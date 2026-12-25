package mx.rutaluvianos.catalogo.domain.error;

/** La foto no existe en ese producto (404). */
public class ImagenNoEncontrada extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ImagenNoEncontrada() {
        super("Esa foto no existe");
    }
}
