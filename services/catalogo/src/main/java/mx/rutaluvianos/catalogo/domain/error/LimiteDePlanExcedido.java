package mx.rutaluvianos.catalogo.domain.error;

/**
 * Se pasaría del límite del plan, de productos o de unidades (409; docs/84 R5, C11; docs/88 P10 y P11). El mensaje dice cuánto
 * permite el plan, para que la persona sepa qué hacer.
 */
public class LimiteDePlanExcedido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    private LimiteDePlanExcedido(String mensaje) {
        super(mensaje);
    }

    public static LimiteDePlanExcedido deProductos(int limite) {
        return new LimiteDePlanExcedido("Tu plan permite %d productos y ya los tienes".formatted(limite));
    }

    public static LimiteDePlanExcedido deUnidades(int limite, long enStock) {
        return new LimiteDePlanExcedido("Tu plan permite %d unidades en stock y ya tienes %d".formatted(limite, enStock));
    }
}
