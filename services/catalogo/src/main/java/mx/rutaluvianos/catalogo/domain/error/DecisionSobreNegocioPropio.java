package mx.rutaluvianos.catalogo.domain.error;

/** Un admin no decide sobre un negocio que es suyo: ni aprueba, ni rechaza, ni suspende, ni autoriza (403; docs/87 N23). */
public class DecisionSobreNegocioPropio extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public DecisionSobreNegocioPropio() {
        super("No puedes decidir sobre un negocio que es tuyo");
    }
}
