package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.identidad.application.dto.SolicitudDeAnulacionDeInvitacion;
import mx.rutaluvianos.identidad.application.port.entrada.AnularInvitacion;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioInvitaciones;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaDeInvitaciones;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.identidad.domain.error.SinPermisoParaAsignar;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;
import mx.rutaluvianos.identidad.domain.estado.EstadoInvitacion;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Invitacion;
import mx.rutaluvianos.identidad.domain.politica.ReglasDeAsignacionDeRoles;
import mx.rutaluvianos.identidad.domain.politica.SegundoPasoObligatorio;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.PermisoUsado;

/**
 * Anular una invitación antes de que se acepte: su enlace deja de valer (docs/83 I14).
 *
 * <p><strong>Quién:</strong> el dueño <em>de ese negocio</em> anula las de su negocio, y el admin las de
 * plataforma (el mismo ámbito en que se invita; {@code SIN_PERMISO_PARA_ASIGNAR} si no). El negocio sale
 * de la <strong>invitación guardada</strong>, nunca de lo que el cliente diga: el dueño de X no puede
 * anular una del negocio Y aunque conozca su identificador.</p>
 *
 * <p><strong>Idempotente</strong> como {@code RevocarRol}: si no existe, o ya estaba anulada, responde igual
 * y sin cambios. La anulación es una escritura condicionada ({@code PENDIENTE} → {@code ANULADA}), así que
 * no pisa una aceptación que entró a la vez: una invitación ya aceptada se rechaza con 409, no se
 * «des-acepta». Todo con su auditoría, en la misma transacción (decisión 254).</p>
 */
public final class ServicioAnularInvitacion implements AnularInvitacion {

    private final RepositorioInvitaciones invitaciones;
    private final RepositorioRoles roles;
    private final OperacionAuditada auditada;
    private final Reloj reloj;

    public ServicioAnularInvitacion(RepositorioInvitaciones invitaciones, RepositorioRoles roles,
            OperacionAuditada auditada, Reloj reloj) {
        this.invitaciones = Objects.requireNonNull(invitaciones, "El repositorio de invitaciones es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.auditada = Objects.requireNonNull(auditada, "La operación auditada es obligatoria");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
    }

    @Override
    public void ejecutar(SolicitudDeAnulacionDeInvitacion solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de anulación es obligatoria");
        Objects.requireNonNull(solicitud.quien(), "Quien anula es obligatorio");
        Objects.requireNonNull(solicitud.invitacion(), "La invitación es obligatoria");
        Instant ahora = reloj.ahora();
        UUID idSolicitado = solicitud.invitacion().valor();

        auditada.ejecutar(
                () -> anular(solicitud, ahora),
                resultado -> eventoDeExito(solicitud, resultado, ahora),
                rechazo -> AuditoriaDeInvitaciones.evento(AuditoriaDeInvitaciones.ANULAR,
                        ResultadoDeAuditoria.NEGADO, solicitud.quien().valor(), idSolicitado, null, null,
                        ahora, solicitud.ip(), solicitud.userAgent(),
                        AuditoriaDeInvitaciones.deRechazo(rechazo, null, null)));
    }

    private Resultado anular(SolicitudDeAnulacionDeInvitacion solicitud, Instant ahora) {
        List<AsignacionDeRol> rolesDeQuien = roles.vigentesDe(solicitud.quien(), ahora);
        if (!solicitud.conSegundoPaso() && SegundoPasoObligatorio.aplicaA(rolesDeQuien, ahora)) {
            throw new SegundoPasoRequerido();
        }

        Optional<Invitacion> hallada = invitaciones.buscarPorId(solicitud.invitacion());
        if (hallada.isEmpty()) {
            return new Resultado(null, false);
        }
        Invitacion invitacion = hallada.orElseThrow();

        // El ámbito sale de la invitación guardada: dueño de ESE negocio, o admin si es de plataforma.
        UUID negocio = invitacion.negocioId().orElse(null);
        boolean puede = negocio == null
                ? ReglasDeAsignacionDeRoles.esAdministrador(rolesDeQuien, ahora)
                : ReglasDeAsignacionDeRoles.esDuenoDe(rolesDeQuien, negocio, ahora);
        if (!puede) {
            throw new SinPermisoParaAsignar(negocio == null
                    ? "Solo un administrador puede anular una invitación de la plataforma"
                    : "Solo el dueño de ese negocio puede anular sus invitaciones");
        }

        if (invitaciones.anular(invitacion.id(), ahora)) {
            return new Resultado(invitacion, true);
        }
        // No cambió nada: o ya estaba anulada (idempotente) o la aceptaron antes (no se des-acepta).
        EstadoInvitacion actual = invitaciones.buscarPorId(invitacion.id())
                .map(Invitacion::estado).orElse(EstadoInvitacion.ANULADA);
        if (actual == EstadoInvitacion.ACEPTADA) {
            throw new TransicionInvalida("Esa invitación ya fue aceptada y no se puede anular");
        }
        return new Resultado(invitacion, false);
    }

    private EventoDeAuditoria eventoDeExito(SolicitudDeAnulacionDeInvitacion solicitud, Resultado resultado,
            Instant ahora) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("cambio", resultado.invitacion() != null && resultado.cambio());
        datos.put("existia", resultado.invitacion() != null);
        UUID negocio = null;
        PermisoUsado permiso = null;
        if (resultado.invitacion() != null) {
            datos.put("rol", resultado.invitacion().rol().codigo());
            negocio = resultado.invitacion().negocioId().orElse(null);
            permiso = new PermisoUsado("rol", negocio == null ? Rol.ADMIN.codigo() : Rol.DUENO.codigo());
        }
        return AuditoriaDeInvitaciones.evento(AuditoriaDeInvitaciones.ANULAR, ResultadoDeAuditoria.OK,
                solicitud.quien().valor(), solicitud.invitacion().valor(), negocio, permiso, ahora,
                solicitud.ip(), solicitud.userAgent(), datos);
    }

    /** {@code invitacion == null}: no existía. {@code cambio}: esta llamada fue la que la anuló. */
    private record Resultado(Invitacion invitacion, boolean cambio) {
    }
}
