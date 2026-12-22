package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;

/**
 * Lo que llega para restablecer la contraseña olvidada (docs/85 §2, decisión 267): el correo, el código
 * {@code RECUPERAR} que llegó a ese correo y la contraseña nueva.
 *
 * <p>El código y la contraseña viajan en claro solo en memoria. {@link #toString()} los oculta y
 * enmascara el correo y la IP: nada de esto debe llegar a un log (docs/85 C11).</p>
 */
public record SolicitudDeRestablecimiento(String correo,
                                          String codigo,
                                          String nuevaContrasena,
                                          String ip,
                                          String userAgent) {

    @Override
    public String toString() {
        return "SolicitudDeRestablecimiento[correo=%s, ip=%s, codigo y contraseña ocultos]"
                .formatted(Enmascarador.correo(correo), Enmascarador.ip(ip));
    }
}
