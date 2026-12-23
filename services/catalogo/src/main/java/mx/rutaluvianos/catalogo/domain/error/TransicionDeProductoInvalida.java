package mx.rutaluvianos.catalogo.domain.error;

/** Ese paso no existe en la máquina de estados del producto (409; docs/88 P29). AGOTADO nunca lo marca el negocio. */
public class TransicionDeProductoInvalida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public TransicionDeProductoInvalida() {
        super("Ese paso no es válido en el estado actual del producto");
    }
}
