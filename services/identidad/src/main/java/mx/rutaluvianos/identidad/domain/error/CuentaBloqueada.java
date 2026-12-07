package mx.rutaluvianos.identidad.domain.error;


/**
 * La cuenta esta bloqueada: no puede iniciar sesion, ni con codigo por correo (invariante 7 de
 * docs/50 seccion 3.3).
 *
 * <p>Se llama {@code CuentaBloqueada} para no chocar con el evento
 * {@link mx.rutaluvianos.identidad.domain.evento.UsuarioBloqueado} (docs/50 seccion 12). La lanza el
 * agregado {@code Usuario} desde {@code exigirEntradaPermitida()}, que es quien decide los estados
 * que no entran (decision 137). Respuesta HTTP 403 con el mensaje de docs/50 seccion 8.</p>
 */
public class CuentaBloqueada extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    /** Mensaje exacto de docs/50 seccion 8, en un solo lugar. */
    public static final String MENSAJE = "Tu cuenta está bloqueada. Escríbenos";

    public CuentaBloqueada() {
        super(MENSAJE);
    }

    public CuentaBloqueada(String mensaje) {
        super(mensaje);
    }
}
