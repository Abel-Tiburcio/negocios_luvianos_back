package mx.rutaluvianos.catalogo.domain.error;

/** Ya hay un artículo con ese SKU en el negocio (409; docs/88 P25). En otro negocio sí se permite. */
public class SkuRepetido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public SkuRepetido() {
        super("Ya tienes un artículo con ese SKU");
    }
}
