package mx.rutaluvianos.catalogo.domain.error;

/** Ya hay una categoría con ese nombre bajo el mismo padre, o un atributo con ese nombre en la categoría (409). */
public class NombreRepetido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public NombreRepetido(String mensaje) {
        super(mensaje);
    }
}
