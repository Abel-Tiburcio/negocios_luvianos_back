package mx.rutaluvianos.identidad.application.dobles;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.identidad.application.port.salida.RepositorioInvitaciones;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;
import mx.rutaluvianos.identidad.domain.estado.EstadoInvitacion;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.instantanea.EstadoDeLaInvitacion;
import mx.rutaluvianos.identidad.domain.modelo.Invitacion;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.InvitacionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Doble en memoria de {@link RepositorioInvitaciones}: guarda <strong>copias</strong> y se porta como la
 * base: {@code gastar} y {@code anular} son condicionados (solo cambian una {@code PENDIENTE}), y el
 * índice de «una sola pendiente por correo + rol + negocio» se simula en {@code guardar}.
 */
public final class RepositorioInvitacionesEnMemoria implements RepositorioInvitaciones {

    private final Map<InvitacionId, Invitacion> porId = new LinkedHashMap<>();

    @Override
    public void guardar(Invitacion invitacion) {
        boolean hayOtraPendiente = invitacion.estado() == EstadoInvitacion.PENDIENTE
                && porId.values().stream().anyMatch(otra -> !otra.id().equals(invitacion.id())
                        && otra.estado() == EstadoInvitacion.PENDIENTE
                        && otra.correo().mismoQue(invitacion.correo())
                        && otra.rol() == invitacion.rol()
                        && otra.negocioId().equals(invitacion.negocioId()));
        if (hayOtraPendiente) {
            throw new ConcurrenciaEnConflicto();
        }
        porId.put(invitacion.id(), copia(invitacion));
    }

    @Override
    public Optional<Invitacion> buscarPorId(InvitacionId id) {
        return Optional.ofNullable(porId.get(id)).map(RepositorioInvitacionesEnMemoria::copia);
    }

    @Override
    public Optional<Invitacion> buscarPorHuella(String huella) {
        return porId.values().stream()
                .filter(invitacion -> invitacion.huellaDelEnlace().equals(huella))
                .findFirst()
                .map(RepositorioInvitacionesEnMemoria::copia);
    }

    @Override
    public int cerrarPendientes(Correo correo, Rol rol, UUID negocioId, Instant ahora) {
        int anuladas = 0;
        for (Invitacion invitacion : List.copyOf(porId.values())) {
            boolean coincide = invitacion.estado() == EstadoInvitacion.PENDIENTE
                    && invitacion.correo().mismoQue(correo)
                    && invitacion.rol() == rol
                    && invitacion.negocioId().equals(Optional.ofNullable(negocioId));
            if (!coincide) {
                continue;
            }
            boolean vencida = !invitacion.venceEn().isAfter(ahora);
            porId.put(invitacion.id(), conEstado(invitacion,
                    vencida ? EstadoInvitacion.VENCIDA : EstadoInvitacion.ANULADA, ahora));
            if (!vencida) {
                anuladas++;
            }
        }
        return anuladas;
    }

    @Override
    public boolean gastar(InvitacionId id, UsuarioId quien, Instant ahora) {
        Invitacion actual = porId.get(id);
        if (actual == null || !actual.estaVigente(ahora)) {
            return false;
        }
        Invitacion nueva = copia(actual);
        nueva.aceptar(quien, ahora);
        porId.put(id, nueva);
        return true;
    }

    @Override
    public boolean anular(InvitacionId id, Instant ahora) {
        Invitacion actual = porId.get(id);
        if (actual == null || actual.estado() != EstadoInvitacion.PENDIENTE) {
            return false;
        }
        porId.put(id, conEstado(actual, EstadoInvitacion.ANULADA, ahora));
        return true;
    }

    /** No es del puerto: mirar lo guardado desde la prueba. */
    public List<Invitacion> todas() {
        return porId.values().stream().map(RepositorioInvitacionesEnMemoria::copia).toList();
    }

    /** No es del puerto: las que siguen PENDIENTE de ese correo y rol. */
    public long pendientesDe(String correo, Rol rol) {
        return porId.values().stream()
                .filter(i -> i.estado() == EstadoInvitacion.PENDIENTE && i.correo().valor().equals(correo)
                        && i.rol() == rol)
                .count();
    }

    private static Invitacion conEstado(Invitacion invitacion, EstadoInvitacion estado, Instant ahora) {
        return Invitacion.reconstruir(new EstadoDeLaInvitacion(invitacion.id(), invitacion.correo(),
                invitacion.rol(), invitacion.negocioId().orElse(null), invitacion.invitadoPor(),
                invitacion.huellaDelEnlace(), invitacion.creadoEn(), invitacion.venceEn(), estado, null, null,
                ahora));
    }

    private static Invitacion copia(Invitacion i) {
        return Invitacion.reconstruir(new EstadoDeLaInvitacion(i.id(), i.correo(), i.rol(),
                i.negocioId().orElse(null), i.invitadoPor(), i.huellaDelEnlace(), i.creadoEn(), i.venceEn(),
                i.estado(), i.aceptadaEn().orElse(null), i.usuarioId().orElse(null), i.actualizadoEn()));
    }
}
