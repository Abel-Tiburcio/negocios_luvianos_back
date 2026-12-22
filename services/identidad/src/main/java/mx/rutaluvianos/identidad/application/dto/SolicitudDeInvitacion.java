package mx.rutaluvianos.identidad.application.dto;

import java.util.UUID;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Lo que pide invitar: quién invita (sale del token, nunca del cuerpo), a qué correo, con qué rol y en
 * qué negocio ({@code null} = plataforma). {@code conSegundoPaso} dice si el acceso trae la marca del
 * segundo paso; {@code ip} y {@code userAgent} son solo para la auditoría.
 */
public record SolicitudDeInvitacion(UsuarioId invitador,
                                    String correo,
                                    String rol,
                                    UUID negocioId,
                                    boolean conSegundoPaso,
                                    String ip,
                                    String userAgent) {

    /** El correo va enmascarado si esto llega a un registro (docs/50 §14). */
    @Override
    public String toString() {
        return "SolicitudDeInvitacion[invitador=%s, correo=%s, rol=%s, negocioId=%s]"
                .formatted(invitador, Enmascarador.correo(correo), rol, negocioId);
    }
}
