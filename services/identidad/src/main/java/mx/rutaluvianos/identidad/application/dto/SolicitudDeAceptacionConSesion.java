package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Aceptar una invitación <strong>con una cuenta que ya existe</strong> (decisión 258): quien acepta es
 * quien tiene la sesión (sale del token de acceso, nunca del cuerpo) y el enlace tiene que ser de su correo.
 */
public record SolicitudDeAceptacionConSesion(UsuarioId quien,
                                             String token,
                                             boolean conSegundoPaso,
                                             String ip,
                                             String userAgent) {

    @Override
    public String toString() {
        return "SolicitudDeAceptacionConSesion[quien=%s, token oculto]".formatted(quien);
    }
}
