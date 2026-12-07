package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import java.time.Instant;

/**
 * Respuesta de {@code POST /v1/sesiones/refrescar} con 200 (docs/71 §2.2).
 *
 * <p>Cuatro campos, ni uno mas: el acceso nuevo ({@code token}, un JWT que vence en
 * {@code expiraEn}), el refresco <strong>rotado</strong> ({@code tokenDeRefresco}) y su vencimiento
 * ({@code expiraRefresco}, el de la familia: refrescar no lo alarga). El refresco que llego en la
 * peticion ya no sirve.</p>
 *
 * <p>Los dos valores en claro se muestran una sola vez; {@link #toString()} los oculta (H-01).</p>
 */
public record RefrescoRespuesta(String token,
                                Instant expiraEn,
                                String tokenDeRefresco,
                                Instant expiraRefresco) {

    /** Los dos tokens en claro nunca se imprimen (docs/50 §14, H-01). */
    @Override
    public String toString() {
        return "RefrescoRespuesta[expiraEn=%s, expiraRefresco=%s, tokens ocultos]"
                .formatted(expiraEn, expiraRefresco);
    }
}
