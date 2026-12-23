package mx.rutaluvianos.catalogo.domain.error;

/** Un importe (precio o costo) que no se acepta: no es número, es de más de 2 decimales, de más de 12 dígitos o no cumple su signo (400). */
public class ImporteInvalido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public ImporteInvalido(String mensaje) {
        super(mensaje);
    }
}
