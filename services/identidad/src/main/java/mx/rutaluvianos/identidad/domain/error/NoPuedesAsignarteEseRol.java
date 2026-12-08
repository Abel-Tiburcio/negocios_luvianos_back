package mx.rutaluvianos.identidad.domain.error;

/**
 * Alguien intentó darse un rol a sí mismo (docs/69 §6, regla 1).
 *
 * <p>Es una escalada de privilegios: quien puede repartir roles no se los reparte a sí mismo, porque
 * así un dueño podría convertirse en otra cosa sin que nadie más lo autorice. Se responde
 * <strong>409</strong>: el conflicto es con la propia identidad de quien pide, no con su nivel de
 * permiso (que puede ser suficiente para otra persona).</p>
 */
public class NoPuedesAsignarteEseRol extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public NoPuedesAsignarteEseRol(String mensaje) {
        super(mensaje);
    }
}
