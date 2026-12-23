package mx.rutaluvianos.catalogo.domain.error;

import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;

/** Ese paso no existe en la máquina de estados del negocio (409; docs/87 N17). No cambia nada. */
public class TransicionDeNegocioInvalida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public TransicionDeNegocioInvalida(EstadoDeNegocio desde, EstadoDeNegocio hacia) {
        super("Un negocio en %s no puede pasar a %s".formatted(desde, hacia));
    }
}
