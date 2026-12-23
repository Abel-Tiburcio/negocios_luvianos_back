package mx.rutaluvianos.catalogo.domain.error;

import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;

/** En revisión o suspendido el dueño no edita los datos del negocio (409; docs/87 🟡 2). */
public class NegocioNoEditable extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public NegocioNoEditable(EstadoDeNegocio estado) {
        super("Un negocio en %s no se puede editar".formatted(estado));
    }
}
