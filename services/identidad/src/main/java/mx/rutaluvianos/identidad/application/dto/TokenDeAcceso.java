package mx.rutaluvianos.identidad.application.dto;

import java.time.Instant;
import java.util.Objects;

/**
 * El token de acceso ya firmado y el instante en que vence (docs/70 §3.1).
 *
 * <p>Lo produce el puerto {@code EmisorDeTokens} y lo devuelve {@code IniciarSesion}. El valor en
 * claro se entrega <strong>una sola vez</strong> al cliente: no se guarda en la base ni se puede
 * recuperar después, porque el acceso es un JWT y la tabla {@code sesion} solo conoce el hash del
 * <em>refresco</em> (docs/70 §1).</p>
 *
 * <p>{@code expiraEn} es el vencimiento del <strong>acceso</strong> (15 min en producción, 12 h en
 * {@code qa}), no el del refresco: ese es {@code Sesion.expiraEn()} y viaja aparte en la respuesta
 * como {@code expiraRefresco}.</p>
 */
public record TokenDeAcceso(String valor, Instant expiraEn) {

    public TokenDeAcceso {
        Objects.requireNonNull(valor, "El token de acceso es obligatorio");
        Objects.requireNonNull(expiraEn, "El vencimiento del token de acceso es obligatorio");
    }

    /** El token en claro nunca se imprime: un log con el token es una sesión regalada (H-01). */
    @Override
    public String toString() {
        return "TokenDeAcceso[expiraEn=%s, token oculto]".formatted(expiraEn);
    }
}
