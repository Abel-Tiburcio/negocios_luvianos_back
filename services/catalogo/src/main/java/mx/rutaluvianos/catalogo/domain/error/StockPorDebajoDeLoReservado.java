package mx.rutaluvianos.catalogo.domain.error;

/** El stock nuevo sería menor que las unidades reservadas (409; docs/88 P16). */
public class StockPorDebajoDeLoReservado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public StockPorDebajoDeLoReservado() {
        super("El stock no puede quedar por debajo de las unidades reservadas");
    }
}
