package mx.rutaluvianos.catalogo.domain.error;

/** No existe esa categoría (404). */
public class CategoriaNoEncontrada extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public CategoriaNoEncontrada() {
        super("No existe esa categoría");
    }
}
