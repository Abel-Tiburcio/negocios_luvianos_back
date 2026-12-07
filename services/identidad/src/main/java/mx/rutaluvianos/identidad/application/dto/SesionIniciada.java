package mx.rutaluvianos.identidad.application.dto;

import java.time.Instant;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.SesionId;

/**
 * Lo que devuelve {@code IniciarSesion} (docs/55 seccion 5, CU-04).
 *
 * <p><strong>El token en claro se entrega una sola vez:</strong> no hay forma de recuperarlo
 * despues, porque la base solo guarda su hash (docs/55 seccion 7).</p>
 *
 * <p>{@code motivoSuspension} solo tiene sentido con estado {@code SUSPENDIDO}: el agregado
 * {@code Usuario} guarda desde la decision 138 la fecha y el motivo de la suspension.</p>
 */
public record SesionIniciada(String token,
                             SesionId sesionId,
                             Instant expiraEn,
                             EstadoUsuario estado,
                             boolean puedeComprar,
                             boolean puedeVender,
                             Optional<String> motivoSuspension) {

    /** El token en claro nunca se imprime: un log con el token es una sesion regalada (H-01). */
    @Override
    public String toString() {
        return """
                SesionIniciada[sesionId=%s, expiraEn=%s, estado=%s, puedeComprar=%s, puedeVender=%s, \
                motivoSuspension=%s, token=%s]\
                """.formatted(sesionId, expiraEn, estado, puedeComprar,
                        puedeVender, motivoSuspension, "oculto");
    }
}
