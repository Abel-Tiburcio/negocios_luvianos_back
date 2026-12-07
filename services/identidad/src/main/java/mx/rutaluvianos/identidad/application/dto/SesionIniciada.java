package mx.rutaluvianos.identidad.application.dto;

import java.time.Instant;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.SesionId;

/**
 * Lo que devuelve {@code IniciarSesion} (docs/55 seccion 5, CU-04; contrato en docs/70 §5).
 *
 * <p><strong>Dos tokens, no uno:</strong></p>
 * <ul>
 *   <li>{@code token} es el <strong>acceso</strong> (JWT firmado) y vence en {@code expiraEn}:
 *       15 minutos en produccion, 12 horas en {@code qa} (docs/70 §2).</li>
 *   <li>{@code tokenDeRefresco} es <strong>opaco</strong> y vence en {@code expiraRefresco}: 12 h, o
 *       30 dias con «recordarme». En la base solo queda su SHA-256.</li>
 * </ul>
 *
 * <p>Los dos valores en claro se entregan una sola vez y no se pueden recuperar despues. Por eso
 * {@link #toString()} los oculta: un log con un token es una sesion regalada (H-01).</p>
 *
 * <p>{@code motivoSuspension} solo tiene sentido con estado {@code SUSPENDIDO}: el agregado
 * {@code Usuario} guarda desde la decision 138 la fecha y el motivo de la suspension.</p>
 */
public record SesionIniciada(String token,
                             Instant expiraEn,
                             String tokenDeRefresco,
                             Instant expiraRefresco,
                             SesionId sesionId,
                             EstadoUsuario estado,
                             boolean puedeComprar,
                             boolean puedeVender,
                             Optional<String> motivoSuspension) {

    /** Los dos tokens en claro nunca se imprimen: un log con un token es una sesion regalada (H-01). */
    @Override
    public String toString() {
        return """
                SesionIniciada[sesionId=%s, expiraEn=%s, expiraRefresco=%s, estado=%s, \
                puedeComprar=%s, puedeVender=%s, motivoSuspension=%s, tokens ocultos]\
                """.formatted(sesionId, expiraEn, expiraRefresco, estado, puedeComprar,
                puedeVender, motivoSuspension);
    }
}
