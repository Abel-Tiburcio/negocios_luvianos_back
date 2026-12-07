package mx.rutaluvianos.identidad.application.dto;

import java.time.Instant;

/**
 * Lo que devuelve {@code RefrescarSesion} (docs/71 §2.2).
 *
 * <p>El acceso nuevo es un JWT y vence en {@code expiraEn} (15 min; 12 h en {@code qa}). El
 * {@code tokenDeRefresco} es <strong>otro</strong> refresco opaco: el que llego queda quemado y en
 * la base solo se guarda el SHA-256 del nuevo. {@code expiraRefresco} es el vencimiento de la
 * familia, que <strong>no se alarga</strong> al refrescar (docs/71 §2.6).</p>
 *
 * <p>Los dos valores en claro se muestran una sola vez. {@link #toString()} los oculta: un log con
 * un token es una sesion regalada (H-01).</p>
 */
public record SesionRefrescada(String token,
                               Instant expiraEn,
                               String tokenDeRefresco,
                               Instant expiraRefresco) {

    /** Los dos tokens en claro nunca se imprimen (docs/50 §14, H-01). */
    @Override
    public String toString() {
        return "SesionRefrescada[expiraEn=%s, expiraRefresco=%s, tokens ocultos]"
                .formatted(expiraEn, expiraRefresco);
    }
}
