package mx.rutaluvianos.catalogo.domain.error;

/**
 * Los bytes del archivo no son JPG, PNG ni WebP (415; docs/90 F7 y F10). El tipo se decide por los bytes, nunca por lo que el
 * archivo diga ser.
 */
public class FormatoDeImagenNoSoportado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public FormatoDeImagenNoSoportado(String mensaje) {
        super(mensaje);
    }
}
