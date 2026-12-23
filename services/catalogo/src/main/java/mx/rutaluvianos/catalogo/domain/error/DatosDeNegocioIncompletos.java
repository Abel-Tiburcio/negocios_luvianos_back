package mx.rutaluvianos.catalogo.domain.error;

import java.util.List;

/** Al negocio le falta algo para pedir revisión (400; docs/84 C3): dice QUÉ falta, nunca lo que mandó la persona. */
public class DatosDeNegocioIncompletos extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    private final transient List<String> faltan;

    public DatosDeNegocioIncompletos(List<String> faltan) {
        super("Faltan datos para pedir la revisión: %s".formatted(String.join(", ", faltan)));
        this.faltan = List.copyOf(faltan);
    }

    public List<String> faltan() {
        return faltan;
    }
}
