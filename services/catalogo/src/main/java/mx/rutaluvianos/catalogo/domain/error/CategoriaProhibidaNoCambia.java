package mx.rutaluvianos.catalogo.domain.error;

/** Una categoría prohibida no cambia nunca, ni lleva hijas ni atributos (409; docs/84 C5). */
public class CategoriaProhibidaNoCambia extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public CategoriaProhibidaNoCambia() {
        super("Una categoría prohibida no se puede cambiar ni abrir");
    }
}
