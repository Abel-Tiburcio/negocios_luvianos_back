package mx.rutaluvianos.identidad.application.dto;

import java.util.Objects;

import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Quién pide un paso del segundo paso y desde dónde: lo que sale del acceso intermedio y de la
 * conexión, nunca del cuerpo de la petición. La IP y el agente solo sirven para la auditoría.
 */
public record ContextoDeSegundoPaso(UsuarioId usuarioId, String ip, String userAgent) {

    public ContextoDeSegundoPaso {
        Objects.requireNonNull(usuarioId, "El usuario es obligatorio");
    }
}
