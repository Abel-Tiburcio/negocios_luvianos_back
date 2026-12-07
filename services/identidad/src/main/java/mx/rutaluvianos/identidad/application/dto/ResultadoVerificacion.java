package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Lo que devuelven {@code VerificarCorreo} y {@code ConfirmarTelefono}: el estado en que quedo
 * la cuenta, que puede seguir PENDIENTE o ya haber pasado a ACTIVO (docs/54 seccion 3, CU-02).
 */
public record ResultadoVerificacion(UsuarioId id, EstadoUsuario estado) {
}
