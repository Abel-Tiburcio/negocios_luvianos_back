package mx.rutaluvianos.identidad.application.dto;

/**
 * Resultado de aceptar: el rol que quedó asignado (el efecto de {@code POST /v1/roles}), si la cuenta se
 * creó ahora y si la persona tiene que activar el segundo paso antes de usar nada (rol de plataforma).
 */
public record InvitacionAceptada(RolAsignado rol, boolean cuentaNueva, boolean requiereSegundoPaso) {
}
