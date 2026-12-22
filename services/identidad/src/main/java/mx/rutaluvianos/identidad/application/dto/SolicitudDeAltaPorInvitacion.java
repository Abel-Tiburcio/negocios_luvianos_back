package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;

/**
 * Aceptar una invitación <strong>sin tener cuenta</strong>: el enlace más los datos para crearla. El
 * correo no se pide: es el de la invitación (el enlace llegó a ese correo). La contraseña la escribe la
 * persona y la invitadora nunca la ve (I17).
 */
public record SolicitudDeAltaPorInvitacion(String token,
                                           String nombre,
                                           String apellidos,
                                           String telefono,
                                           String contrasena,
                                           String ip,
                                           String userAgent) {

    /** Sin el enlace, sin la contraseña y con los datos personales tapados. */
    @Override
    public String toString() {
        return "SolicitudDeAltaPorInvitacion[token oculto, nombre=oculto, telefono=%s, contrasena oculta]"
                .formatted(Enmascarador.telefono(telefono));
    }
}
