package mx.rutaluvianos.identidad.domain.error;

/**
 * Quien pide no puede dar, revocar ni ver los roles de ese ámbito (docs/69 §6, reglas 2 y 3).
 *
 * <p>Solo el <strong>dueño del negocio</strong> o un <strong>admin</strong> de la plataforma
 * gestionan roles de un negocio; un dueño <strong>no</strong> puede repartir los roles de
 * plataforma ({@code admin}, {@code operador}, {@code cobranza}, {@code soporte}). Las dos cosas
 * son el mismo «no puedes», y por eso comparten error y respuesta 403.</p>
 *
 * <p>Se hereda de {@link SinPermiso}: el matiz sirve para que la app distinga el código, no para
 * cambiar que es un permiso denegado.</p>
 */
public class SinPermisoParaAsignar extends SinPermiso {

    private static final long serialVersionUID = 1L;

    public SinPermisoParaAsignar(String mensaje) {
        super(mensaje);
    }
}
