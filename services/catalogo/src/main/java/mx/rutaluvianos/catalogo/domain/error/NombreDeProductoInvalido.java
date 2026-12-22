package mx.rutaluvianos.catalogo.domain.error;

/** El nombre del producto está vacío o es demasiado largo (400). */
public class NombreDeProductoInvalido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public NombreDeProductoInvalido(String mensaje) {
        super(mensaje);
    }
}
