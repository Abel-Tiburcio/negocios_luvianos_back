package mx.rutaluvianos.catalogo.domain.error;

/** No existe ese atributo en esa categoría (404). */
public class AtributoNoEncontrado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public AtributoNoEncontrado() {
        super("No existe ese atributo en esa categoría");
    }
}
