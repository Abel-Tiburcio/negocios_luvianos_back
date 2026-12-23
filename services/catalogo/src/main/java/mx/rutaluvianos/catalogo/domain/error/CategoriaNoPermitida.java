package mx.rutaluvianos.catalogo.domain.error;

/**
 * Esa categoría no se puede elegir para el negocio (403; docs/84 C4 y C5): es cerrada y no está autorizada, es
 * prohibida, o no existe. Un mismo mensaje para los tres casos: no se averigua qué categorías cerradas hay.
 */
public class CategoriaNoPermitida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public CategoriaNoPermitida() {
        super("Esa categoría no se puede elegir para tu negocio");
    }
}
