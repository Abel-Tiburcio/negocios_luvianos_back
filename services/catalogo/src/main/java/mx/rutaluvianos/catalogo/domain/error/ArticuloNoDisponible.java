package mx.rutaluvianos.catalogo.domain.error;

/** El negocio, el producto o el artículo no están activos (409 ARTICULO_NO_DISPONIBLE; docs/94 RV8). El motivo no revela datos internos: no dice cuál ni por qué. */
public class ArticuloNoDisponible extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ArticuloNoDisponible() {
        super("Uno de los artículos no está disponible para la venta");
    }
}
