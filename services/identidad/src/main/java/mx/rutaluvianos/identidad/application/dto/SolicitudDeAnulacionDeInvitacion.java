package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.domain.valor.InvitacionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Quién anula (del token) y cuál invitación; {@code ip} y {@code userAgent} son solo auditoría. */
public record SolicitudDeAnulacionDeInvitacion(UsuarioId quien,
                                               InvitacionId invitacion,
                                               boolean conSegundoPaso,
                                               String ip,
                                               String userAgent) {
}
