package mx.rutaluvianos.identidad.domain.error;

/**
 * El enlace de invitación no sirve (docs/83 I12, I13, I19). Es la <strong>única</strong> respuesta para
 * un enlace inventado, vencido, ya usado, anulado, de otra persona o cuyo invitador ya no puede
 * invitar: mismo mensaje, mismo código y mismo estado HTTP. Quien tiene un enlace no debe poder
 * averiguar por la respuesta en qué estado está ni a qué correo pertenece (como {@link CodigoInvalido}).
 */
public class InvitacionInvalida extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Texto fijo: no lo escribe cada caso de uso, para que nadie lo haga distinto por descuido. */
    public static final String MENSAJE = "Esa invitación no es válida o ya no está disponible";

    public InvitacionInvalida() {
        super(MENSAJE);
    }
}
