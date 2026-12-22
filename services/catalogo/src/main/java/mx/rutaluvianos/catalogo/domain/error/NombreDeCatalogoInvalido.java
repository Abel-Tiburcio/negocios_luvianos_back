package mx.rutaluvianos.catalogo.domain.error;

/** El nombre de una categoría o de un atributo está vacío, es muy largo o trae caracteres que no se aceptan (400). */
public class NombreDeCatalogoInvalido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public NombreDeCatalogoInvalido(String mensaje) {
        super(mensaje);
    }
}
