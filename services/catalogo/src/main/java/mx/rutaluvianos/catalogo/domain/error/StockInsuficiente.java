package mx.rutaluvianos.catalogo.domain.error;

import java.util.UUID;

/** El stock disponible (lo que hay menos lo apartado) no alcanza para el renglón (409 STOCK_INSUFICIENTE; docs/94 RV2, RV3). Dice cuál artículo, no cuántas unidades hay. */
public class StockInsuficiente extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public StockInsuficiente(UUID articuloId) {
        super("No alcanza el stock del artículo %s".formatted(articuloId));
    }
}
