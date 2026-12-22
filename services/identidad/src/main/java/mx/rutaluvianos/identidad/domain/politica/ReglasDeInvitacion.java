package mx.rutaluvianos.identidad.domain.politica;

import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

import mx.rutaluvianos.identidad.domain.error.NoPuedesAsignarteEseRol;
import mx.rutaluvianos.identidad.domain.error.SinPermisoParaAsignar;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Quién puede invitar a qué (docs/43 acciones 10 y 13; decisiones 218 y 234; docs/83 I2 a I7).
 *
 * <p>Usa la <strong>misma lógica de roles</strong> que dar un rol ({@link ReglasDeAsignacionDeRoles}) y
 * el mismo error ({@link SinPermisoParaAsignar}, 403), con el techo de cada quien:</p>
 *
 * <ul>
 *   <li><strong>Un negocio</strong> ({@code negocioId} con valor): solo el {@code dueno} <em>de ese</em>
 *       negocio, y solo {@code encargado} o {@code empleado}. Nunca {@code dueno} (el dueño nace con el
 *       negocio), nunca {@code admin} ni un rol de plataforma. Un admin <strong>no</strong> invita a
 *       negocios ajenos: invitar es de quien manda en ese equipo (docs/43 acción 10).</li>
 *   <li><strong>La plataforma</strong> (sin negocio): solo el {@code admin}, y solo {@code operador},
 *       {@code soporte} o {@code cobranza} (acción 13). Otro {@code admin} no: en el MVP hay uno solo
 *       (decisión 234).</li>
 * </ul>
 *
 * <p>Se vuelve a comprobar <strong>al aceptar</strong>: si quien invitó dejó de ser dueño (o admin)
 * entre tanto, la invitación ya no vale.</p>
 */
public final class ReglasDeInvitacion {

    private static final Set<Rol> QUE_INVITA_EL_DUENO = EnumSet.of(Rol.ENCARGADO, Rol.EMPLEADO);
    private static final Set<Rol> QUE_INVITA_EL_ADMIN = EnumSet.of(Rol.OPERADOR, Rol.SOPORTE, Rol.COBRANZA);

    private ReglasDeInvitacion() {
    }

    /**
     * Nadie se invita a sí mismo: con su propio correo el rol se lo estaría dando a su propia cuenta
     * (misma regla 1 que {@link ReglasDeAsignacionDeRoles#exigirQueNadieSeAsigneASiMismo}).
     */
    public static void exigirQueNoSeInviteASiMismo(Correo quienInvita, Correo invitado) {
        if (quienInvita != null && quienInvita.mismoQue(invitado)) {
            throw new NoPuedesAsignarteEseRol(
                    "No puedes invitarte a ti mismo: pídeselo a otra persona con permiso");
        }
    }

    /** {@code true} si esa persona, con esos roles vigentes, puede invitar a ese rol en ese ámbito. */
    public static boolean puedeInvitar(Collection<AsignacionDeRol> rolesDeQuienInvita, Rol rol,
            UUID negocioId, Instant ahora) {
        if (rol == null || rolesDeQuienInvita == null || ahora == null) {
            return false;
        }
        if (negocioId != null) {
            return ReglasDeAsignacionDeRoles.esDuenoDe(rolesDeQuienInvita, negocioId, ahora)
                    && QUE_INVITA_EL_DUENO.contains(rol);
        }
        return ReglasDeAsignacionDeRoles.esAdministrador(rolesDeQuienInvita, ahora)
                && QUE_INVITA_EL_ADMIN.contains(rol);
    }

    /**
     * @throws SinPermisoParaAsignar si no manda en ese ámbito o si el rol pasa de su techo
     */
    public static void exigirPuedeInvitar(UsuarioId quienInvita, Collection<AsignacionDeRol> rolesDeQuienInvita,
            Rol rol, UUID negocioId, Instant ahora) {
        if (quienInvita == null || rol == null || ahora == null) {
            throw new SinPermisoParaAsignar("No se puede invitar sin saber quién, a qué rol y cuándo");
        }
        if (negocioId != null) {
            if (!ReglasDeAsignacionDeRoles.esDuenoDe(rolesDeQuienInvita, negocioId, ahora)) {
                throw new SinPermisoParaAsignar("Solo el dueño de ese negocio puede invitar a su equipo");
            }
            if (!QUE_INVITA_EL_DUENO.contains(rol)) {
                throw new SinPermisoParaAsignar(
                        "El dueño solo puede invitar a un encargado o a un empleado de su negocio");
            }
            return;
        }
        if (!ReglasDeAsignacionDeRoles.esAdministrador(rolesDeQuienInvita, ahora)) {
            throw new SinPermisoParaAsignar("Solo un administrador puede invitar al personal de la plataforma");
        }
        if (!QUE_INVITA_EL_ADMIN.contains(rol)) {
            throw new SinPermisoParaAsignar(
                    "El administrador solo puede invitar a operador, soporte o cobranza");
        }
    }
}
