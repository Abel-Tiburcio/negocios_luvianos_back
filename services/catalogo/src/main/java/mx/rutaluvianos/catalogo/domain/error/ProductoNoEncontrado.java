package mx.rutaluvianos.catalogo.domain.error;

/** El producto no existe en ese negocio (404). Solo lo ve quien ya tiene rol en el negocio. */
public class ProductoNoEncontrado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ProductoNoEncontrado() {
        super("Ese producto no existe");
    }
}
