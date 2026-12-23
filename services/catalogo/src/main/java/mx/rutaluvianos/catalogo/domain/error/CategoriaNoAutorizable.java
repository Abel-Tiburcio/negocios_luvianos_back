package mx.rutaluvianos.catalogo.domain.error;

/** Solo una categoría CERRADA se autoriza: una abierta no lo necesita y una prohibida nunca (409; docs/87 N20). */
public class CategoriaNoAutorizable extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public CategoriaNoAutorizable() {
        super("Solo se autorizan categorías cerradas");
    }
}
