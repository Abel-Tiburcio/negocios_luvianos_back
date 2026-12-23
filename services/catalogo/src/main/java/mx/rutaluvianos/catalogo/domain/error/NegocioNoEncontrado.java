package mx.rutaluvianos.catalogo.domain.error;

/**
 * El negocio no existe (404). Solo lo ve quien ya tiene rol en ese negocio: quien no lo tiene
 * recibe {@link SinPermiso} antes de llegar aquí, así que no sirve para averiguar qué negocios hay.
 */
public class NegocioNoEncontrado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public NegocioNoEncontrado() {
        super("Ese negocio no existe");
    }
}
