package mx.rutaluvianos.catalogo.domain.error;

/** El árbol de categorías tiene 2 niveles: no se puede crear una hija de una hija (409; docs/05 §4 bis). */
public class CategoriaDemasiadoProfunda extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public CategoriaDemasiadoProfunda() {
        super("El árbol de categorías tiene solo 2 niveles: una categoría hija no puede tener hijas");
    }
}
