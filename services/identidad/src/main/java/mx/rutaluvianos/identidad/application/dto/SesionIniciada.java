package mx.rutaluvianos.identidad.application.dto;

import java.time.Instant;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.SesionId;

/**
 * Lo que devuelve {@code IniciarSesion} (docs/55 seccion 5, CU-04).
 *
 * <p><strong>El token en claro se entrega una sola vez:</strong> no hay forma de recuperarlo
 * despues, porque la base solo guarda su hash (docs/55 seccion 7).</p>
 *
 * <p>{@code motivoSuspension} solo tiene sentido con estado {@code SUSPENDIDO}. Hoy viaja vacio
 * porque el agregado {@code Usuario} no guarda el motivo de la suspension: solo emite el evento
 * {@code UsuarioSuspendido} (docs/50 seccion 6). Ponerlo aqui exige un campo nuevo en el agregado,
 * fuera de esta entrega.</p>
 */
public record SesionIniciada(String token,
                             SesionId sesionId,
                             Instant expiraEn,
                             EstadoUsuario estado,
                             boolean puedeComprar,
                             boolean puedeVender,
                             Optional<String> motivoSuspension) {
}
