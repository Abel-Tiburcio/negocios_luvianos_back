package mx.rutaluvianos.catalogo.domain.estado;

/** Cómo terminó lo que se audita ({@code ok|negado}); un intento rechazado también deja rastro. */
public enum ResultadoDeAuditoria {
    OK("ok"),
    NEGADO("negado");

    private final String codigo;

    ResultadoDeAuditoria(String codigo) {
        this.codigo = codigo;
    }

    /** Texto estable con el que se guarda. */
    public String codigo() {
        return codigo;
    }
}
