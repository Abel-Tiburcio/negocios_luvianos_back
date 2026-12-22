package mx.rutaluvianos.identidad.application.dto;

import java.time.Instant;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Cambiar la contraseña temporal con el acceso intermedio (docs/85 §4, T2).
 *
 * <p>{@code usuarioId} sale del {@code sub} del intermedio; {@code desafioId} y {@code desafioExpira} son
 * su {@code jti} y su {@code exp}: sirven para gastarlo (un solo uso) cuando el cambio sale bien.</p>
 */
public record SolicitudDeCambioForzoso(UsuarioId usuarioId,
                                       String nueva,
                                       String desafioId,
                                       Instant desafioExpira,
                                       String ip,
                                       String userAgent) {

    @Override
    public String toString() {
        return "SolicitudDeCambioForzoso[usuarioId=%s, ip=%s, contraseña y token ocultos]"
                .formatted(usuarioId, Enmascarador.ip(ip));
    }
}
