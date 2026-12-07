package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import java.time.Instant;

import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;

/**
 * Respuesta de {@code POST /v1/sesiones} con 200 (docs/59 seccion 3.5).
 *
 * <p><strong>El token se muestra una sola vez:</strong> en la base solo queda su SHA-256, asi que
 * no hay forma de recuperarlo despues. Si este DTO acaba en un log, {@link #toString()} lo
 * sustituye por {@code oculto}: un log con el token es una sesion regalada (H-01, docs/50
 * seccion 14).</p>
 *
 * <p>{@code motivoSuspension} solo tiene valor con estado {@code SUSPENDIDO}; en el resto de
 * estados viaja como {@code null}.</p>
 */
public record SesionRespuesta(String token,
                              Instant expiraEn,
                              EstadoUsuario estado,
                              boolean puedeComprar,
                              boolean puedeVender,
                              String motivoSuspension) {

    /** El token en claro nunca se imprime (docs/50 §14, H-01). */
    @Override
    public String toString() {
        return """
                SesionRespuesta[expiraEn=%s, estado=%s, puedeComprar=%s, puedeVender=%s, \
                motivoSuspension=%s, token oculto]\
                """.formatted(expiraEn, estado, puedeComprar, puedeVender, motivoSuspension);
    }
}
