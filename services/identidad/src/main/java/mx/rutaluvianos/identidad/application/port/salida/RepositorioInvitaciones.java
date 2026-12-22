package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.Invitacion;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.InvitacionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Puerto de salida de las invitaciones (docs/83 §4). Solo guarda <strong>la huella</strong> del enlace.
 *
 * <p>Los dos cambios de estado que importan ante la concurrencia —gastar y anular— no son un
 * «leer, cambiar, guardar»: son <strong>una escritura condicionada</strong> que devuelve si cambió una
 * fila. De dos aceptaciones simultáneas del mismo enlace solo una recibe {@code true} (I11).</p>
 */
public interface RepositorioInvitaciones {

    /**
     * Inserta una invitación nueva.
     *
     * @throws mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto si otra invitación
     *         {@code PENDIENTE} del mismo correo, rol y negocio se creó a la vez
     */
    void guardar(Invitacion invitacion);

    Optional<Invitacion> buscarPorId(InvitacionId id);

    /** Busca por la huella (SHA-256) del enlace; el valor del enlace nunca llega al repositorio. */
    Optional<Invitacion> buscarPorHuella(String huella);

    /**
     * Cierra las {@code PENDIENTE} del mismo correo, rol y negocio: las ya vencidas pasan a
     * {@code VENCIDA} y las demás a {@code ANULADA} (I8: al reinvitar, la anterior deja de valer).
     *
     * @return cuántas quedaron {@code ANULADA}
     */
    int cerrarPendientes(Correo correo, Rol rol, UUID negocioId, Instant ahora);

    /**
     * Gasta el enlace: pasa a {@code ACEPTADA} <strong>solo si</strong> sigue {@code PENDIENTE} y vigente.
     *
     * @return {@code true} si esta llamada fue la que la gastó; {@code false} si otra se adelantó o ya no valía
     */
    boolean gastar(InvitacionId id, UsuarioId quien, Instant ahora);

    /**
     * Anula la invitación <strong>solo si</strong> sigue {@code PENDIENTE}.
     *
     * @return {@code true} si esta llamada la anuló
     */
    boolean anular(InvitacionId id, Instant ahora);
}
