package mx.rutaluvianos.identidad.domain.instantanea;

import java.time.Instant;
import java.util.UUID;

import mx.rutaluvianos.identidad.domain.estado.EstadoInvitacion;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.InvitacionId;

/**
 * Todo lo guardado de una invitación, para reconstruirla sin 12 parámetros posicionales (mismo
 * criterio que {@link EstadoDelRol}). {@code Invitacion.reconstruir} vuelve a exigir las invariantes.
 *
 * @param negocioId  {@code null} cuando el rol es de plataforma
 * @param aceptadaEn {@code null} salvo en las aceptadas
 * @param usuarioId  {@code null} salvo en las aceptadas
 */
public record EstadoDeLaInvitacion(
        InvitacionId id,
        Correo correo,
        Rol rol,
        UUID negocioId,
        UUID invitadoPor,
        String tokenHash,
        Instant creadoEn,
        Instant venceEn,
        EstadoInvitacion estado,
        Instant aceptadaEn,
        UUID usuarioId,
        Instant actualizadoEn) {
}
