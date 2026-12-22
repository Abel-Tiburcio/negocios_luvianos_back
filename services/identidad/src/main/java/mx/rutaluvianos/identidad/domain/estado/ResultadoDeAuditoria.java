package mx.rutaluvianos.identidad.domain.estado;

/**
 * Como termino lo que se audita (docs/39 seccion 4.10: {@code ok|negado}).
 *
 * <p>{@code NEGADO} tambien se registra: un intento rechazado (sin permiso, codigo malo) es
 * justamente lo que interesa ver despues (docs/83, U2).</p>
 */
public enum ResultadoDeAuditoria {
    OK("ok"),
    NEGADO("negado");

    private final String codigo;

    ResultadoDeAuditoria(String codigo) {
        this.codigo = codigo;
    }

    /** Texto estable con el que se guarda y se intercambia. */
    public String codigo() {
        return codigo;
    }
}
