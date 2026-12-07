package mx.rutaluvianos.identidad.domain.error;

/**
 * Un rol fuera del catálogo cerrado, o una vigencia imposible ({@code hasta} no posterior a
 * {@code desde}).
 *
 * <p>Los dos casos tienen la misma causa: alguien escribió un rol o un periodo que el modelo no
 * admite. docs/43 §10 prohíbe inventar roles, así que un código desconocido <strong>no</strong> se
 * adivina ni se mapea a otro: se rechaza. La base repite la comprobación de la vigencia en
 * {@code chk_usuario_rol_rango} (docs/69 §4).</p>
 */
public class RolInvalido extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public RolInvalido(String mensaje) {
        super(mensaje);
    }
}
