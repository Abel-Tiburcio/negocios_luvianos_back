package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import mx.rutaluvianos.identidad.application.dto.InvitacionAceptada;

/**
 * Respuesta de aceptar (API 1.8.0): el rol que quedó asignado (la misma forma que {@code POST /v1/roles}),
 * si la cuenta se creó ahora y si hay que activar el segundo paso al iniciar sesión (rol de plataforma).
 * No inicia sesión: la persona entra después con su contraseña.
 */
public record InvitacionAceptadaRespuesta(RolAsignadoRespuesta rol,
                                          boolean cuentaNueva,
                                          boolean requiereSegundoPaso) {

    public static InvitacionAceptadaRespuesta de(InvitacionAceptada aceptada) {
        return new InvitacionAceptadaRespuesta(RolAsignadoRespuesta.de(aceptada.rol()),
                aceptada.cuentaNueva(), aceptada.requiereSegundoPaso());
    }
}
