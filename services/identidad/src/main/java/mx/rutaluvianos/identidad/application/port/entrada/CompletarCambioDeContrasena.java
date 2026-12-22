package mx.rutaluvianos.identidad.application.port.entrada;

import mx.rutaluvianos.identidad.application.dto.SolicitudDeCambioForzoso;

/**
 * Cambiar la contraseña temporal con el acceso intermedio de propósito {@code cambio-contrasena}
 * (docs/85 T2 a T5, decisión 270).
 */
public interface CompletarCambioDeContrasena {

    /**
     * Pone la contraseña elegida por la persona, apaga la marca de temporal y gasta el acceso intermedio.
     *
     * @throws mx.rutaluvianos.identidad.domain.error.SesionInvalida si la contraseña ya no es una temporal
     *         vigente (ya se cambió, caducó o la cuenta no puede entrar)
     * @throws mx.rutaluvianos.identidad.domain.error.ContrasenaDebil si la nueva no cumple o es igual a la
     *         temporal (T5); el acceso intermedio no se gasta
     */
    void ejecutar(SolicitudDeCambioForzoso solicitud);
}
