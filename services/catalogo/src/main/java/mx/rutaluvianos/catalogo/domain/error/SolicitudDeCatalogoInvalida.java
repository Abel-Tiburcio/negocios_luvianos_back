package mx.rutaluvianos.catalogo.domain.error;

/** A la solicitud le falta un dato obligatorio o trae uno que no se puede usar (400). */
public class SolicitudDeCatalogoInvalida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public SolicitudDeCatalogoInvalida(String mensaje) {
        super(mensaje);
    }
}
