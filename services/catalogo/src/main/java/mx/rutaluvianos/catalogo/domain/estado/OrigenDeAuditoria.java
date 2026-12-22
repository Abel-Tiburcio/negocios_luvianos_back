package mx.rutaluvianos.catalogo.domain.estado;

/** Desde dónde se hizo lo que se audita ({@code web|android|ios|sistema}). */
public enum OrigenDeAuditoria {
    WEB("web"),
    ANDROID("android"),
    IOS("ios"),
    SISTEMA("sistema");

    private final String codigo;

    OrigenDeAuditoria(String codigo) {
        this.codigo = codigo;
    }

    /** Texto estable con el que se guarda. */
    public String codigo() {
        return codigo;
    }
}
