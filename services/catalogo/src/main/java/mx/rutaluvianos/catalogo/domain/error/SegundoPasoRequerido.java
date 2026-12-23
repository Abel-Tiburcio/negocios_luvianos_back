package mx.rutaluvianos.catalogo.domain.error;

/** Es administradora pero su sesión no pasó el segundo paso: las rutas de administración lo exigen siempre (403). */
public class SegundoPasoRequerido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public SegundoPasoRequerido() {
        super("Falta el segundo paso para administrar el catálogo");
    }
}
