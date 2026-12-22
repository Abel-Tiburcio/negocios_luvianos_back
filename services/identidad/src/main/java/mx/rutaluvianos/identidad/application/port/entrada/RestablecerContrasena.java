package mx.rutaluvianos.identidad.application.port.entrada;

import mx.rutaluvianos.identidad.application.dto.SolicitudDeRestablecimiento;

/**
 * Restablecer la contraseña olvidada con el código {@code RECUPERAR} (docs/85 C1 a C12, decisiones 267 y 268).
 */
public interface RestablecerContrasena {

    /**
     * Cambia la contraseña, cierra todas las sesiones de la persona y le avisa por correo.
     *
     * @throws mx.rutaluvianos.identidad.domain.error.CodigoInvalido con un solo mensaje para correo
     *         inexistente, código vencido, equivocado, ya usado, de otra cuenta o cuenta dada de baja o
     *         bloqueada (C3, C4, C10)
     * @throws mx.rutaluvianos.identidad.domain.error.ContrasenaDebil si la contraseña nueva no cumple (C6);
     *         el código no se gasta
     * @throws mx.rutaluvianos.identidad.domain.error.DemasiadosIntentos tras 5 fallos del mismo correo (C5)
     * @throws mx.rutaluvianos.identidad.domain.error.DemasiadasPeticiones pasado el tope por correo (R8)
     */
    void ejecutar(SolicitudDeRestablecimiento solicitud);
}
