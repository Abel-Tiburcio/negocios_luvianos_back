package mx.rutaluvianos.identidad.domain;

/** El nombre o los apellidos no cumplen las reglas. */
public class NombreInvalido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public NombreInvalido(String mensaje) {
        super(mensaje);
    }
}
