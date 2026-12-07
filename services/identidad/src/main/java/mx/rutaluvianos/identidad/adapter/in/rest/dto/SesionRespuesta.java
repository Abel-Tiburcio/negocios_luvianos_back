package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import java.time.Instant;

import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;

/**
 * Respuesta de {@code POST /v1/sesiones} con 200 (docs/59 §3.5; contrato ampliado en docs/70 §5).
 *
 * <p><strong>Dos tokens, y se muestran una sola vez:</strong></p>
 * <ul>
 *   <li>{@code token}: el <strong>acceso</strong>, ahora un JWT. Vence en {@code expiraEn}
 *       (15 min; 12 h en el perfil {@code qa}).</li>
 *   <li>{@code tokenDeRefresco}: opaco, 43 caracteres. Vence en {@code expiraRefresco} (12 h, o
 *       30 días con «recordarme»). En la base solo queda su SHA-256.</li>
 * </ul>
 *
 * <p>El cambio es <strong>compatible</strong> (MINOR → 1.3.0): quien trataba {@code token} como una
 * cadena opaca sigue funcionando, porque lo único que hace es mandarlo en
 * {@code Authorization: Bearer}. Los dos campos nuevos no rompen a nadie (docs/70 §5).</p>
 *
 * <p>Si este DTO acaba en un log, {@link #toString()} sustituye los dos tokens por {@code ocultos}:
 * un log con un token es una sesión regalada (H-01, docs/50 §14).</p>
 *
 * <p>{@code motivoSuspension} solo tiene valor con estado {@code SUSPENDIDO}; en el resto de estados
 * viaja como {@code null}.</p>
 */
public record SesionRespuesta(String token,
                              Instant expiraEn,
                              String tokenDeRefresco,
                              Instant expiraRefresco,
                              EstadoUsuario estado,
                              boolean puedeComprar,
                              boolean puedeVender,
                              String motivoSuspension) {

    /** Los dos tokens en claro nunca se imprimen (docs/50 §14, H-01). */
    @Override
    public String toString() {
        return """
                SesionRespuesta[expiraEn=%s, expiraRefresco=%s, estado=%s, puedeComprar=%s, \
                puedeVender=%s, motivoSuspension=%s, tokens ocultos]\
                """.formatted(expiraEn, expiraRefresco, estado, puedeComprar, puedeVender,
                motivoSuspension);
    }
}
