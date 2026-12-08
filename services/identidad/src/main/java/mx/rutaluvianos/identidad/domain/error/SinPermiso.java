package mx.rutaluvianos.identidad.domain.error;

/**
 * La persona autenticada no puede hacer esa operación sobre ese recurso (403).
 *
 * <p>Es la raíz de los permisos denegados: quien necesite un matiz —«no puedes asignar ese rol»—
 * hereda de aquí y conserva la misma respuesta HTTP, con un código más preciso para la app
 * (docs/69 §6).</p>
 */
public class SinPermiso extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public SinPermiso(String mensaje) {
        super(mensaje);
    }
}
