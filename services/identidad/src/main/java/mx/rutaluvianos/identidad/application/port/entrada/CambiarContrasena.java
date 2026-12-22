package mx.rutaluvianos.identidad.application.port.entrada;

import mx.rutaluvianos.identidad.application.dto.SolicitudDeCambioDeContrasena;

/**
 * Cambiar la contraseña con la sesión abierta, pidiendo la actual (docs/85 W1 a W8, decisión 269).
 */
public interface CambiarContrasena {

    /**
     * Cambia la contraseña de quien tiene la sesión, cierra sus <em>demás</em> sesiones (la actual sigue
     * abierta) y le avisa por correo.
     *
     * @throws mx.rutaluvianos.identidad.domain.error.ContrasenaActualIncorrecta si la actual no es esa (W2)
     * @throws mx.rutaluvianos.identidad.domain.error.DemasiadosIntentos tras 5 fallos (W2)
     * @throws mx.rutaluvianos.identidad.domain.error.ContrasenaDebil si la nueva no cumple o es igual a la
     *         actual (W3)
     * @throws mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido si es de plataforma y el acceso no
     *         trae el segundo paso (W6)
     */
    void ejecutar(SolicitudDeCambioDeContrasena solicitud);
}
