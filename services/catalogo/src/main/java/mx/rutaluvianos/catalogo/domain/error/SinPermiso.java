package mx.rutaluvianos.catalogo.domain.error;

/**
 * La persona autenticada no tiene rol suficiente en ese negocio (403).
 *
 * <p>El mensaje es siempre el mismo y no dice si el negocio existe: pedir el negocio de otro y
 * pedir uno que no existe deben verse idénticos (docs/84 C23).</p>
 */
public class SinPermiso extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public static final String MENSAJE = "No tienes permiso para hacer eso en ese negocio";

    public SinPermiso() {
        super(MENSAJE);
    }
}
