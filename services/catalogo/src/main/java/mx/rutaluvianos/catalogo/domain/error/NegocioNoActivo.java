package mx.rutaluvianos.catalogo.domain.error;

/** El negocio no está aprobado (BORRADOR, EN_REVISION o SUSPENDIDO): solo un negocio ACTIVO vende (409; docs/88 P2). */
public class NegocioNoActivo extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public NegocioNoActivo() {
        super("Solo un negocio aprobado puede hacer eso: el tuyo todavía no está activo");
    }
}
