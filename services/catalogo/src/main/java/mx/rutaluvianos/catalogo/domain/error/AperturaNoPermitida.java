package mx.rutaluvianos.catalogo.domain.error;

/** Ese cambio de apertura no existe: una categoría existente no pasa a prohibida (409). */
public class AperturaNoPermitida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public AperturaNoPermitida() {
        super("Una categoría existente no se pasa a prohibida; ciérrala si no debe venderse");
    }
}
