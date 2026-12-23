package mx.rutaluvianos.catalogo.domain.error;

/** Otra persona cambió lo mismo antes: la versión que se mandó ya no es la vigente (409; docs/86 K16). */
public class VersionDesactualizada extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public VersionDesactualizada() {
        super("Otra persona cambió esto antes que tú: vuelve a cargarlo y reintenta");
    }
}
