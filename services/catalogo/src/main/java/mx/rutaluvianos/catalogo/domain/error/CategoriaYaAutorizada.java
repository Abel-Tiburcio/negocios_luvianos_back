package mx.rutaluvianos.catalogo.domain.error;

/** Esa categoría ya está autorizada para ese negocio (409). */
public class CategoriaYaAutorizada extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public CategoriaYaAutorizada() {
        super("Esa categoría ya está autorizada para ese negocio");
    }
}
