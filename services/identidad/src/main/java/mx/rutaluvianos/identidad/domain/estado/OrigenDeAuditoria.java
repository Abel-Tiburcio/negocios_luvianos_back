package mx.rutaluvianos.identidad.domain.estado;

/** Desde donde se hizo lo que se audita (docs/39 seccion 4.10: {@code web|android|ios|sistema}). */
public enum OrigenDeAuditoria {
    WEB("web"),
    ANDROID("android"),
    IOS("ios"),
    SISTEMA("sistema");

    private final String codigo;

    OrigenDeAuditoria(String codigo) {
        this.codigo = codigo;
    }

    /** Texto estable con el que se guarda y se intercambia. */
    public String codigo() {
        return codigo;
    }
}
