package mx.rutaluvianos.catalogo.domain.error;

/** El artículo no existe en ese negocio (404). Solo lo ve quien ya tiene rol en el negocio. */
public class ArticuloNoEncontrado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ArticuloNoEncontrado() {
        super("Ese artículo no existe");
    }
}
