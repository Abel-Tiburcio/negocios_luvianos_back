package mx.rutaluvianos.identidad.domain.politica;

import java.time.Instant;
import java.util.Collection;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.error.NoPuedesAsignarteEseRol;
import mx.rutaluvianos.identidad.domain.error.SinPermiso;
import mx.rutaluvianos.identidad.domain.error.SinPermisoParaAsignar;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Quién puede dar, quitar y mirar roles (docs/69 §6, reglas 1 a 3).
 *
 * <p>Es una política del dominio porque la respuesta no depende del transporte ni de la base: depende
 * de <strong>qué es la persona que pide</strong> y de <strong>en qué ámbito</strong> quiere actuar. Los
 * casos de uso ({@code AsignarRol}, {@code RevocarRol}, {@code ConsultarRoles}) la llaman; así la regla
 * vive en un solo sitio y no se puede cumplir en un endpoint y olvidar en otro.</p>
 *
 * <p><strong>La regla, en una frase:</strong> un {@code admin} manda en la plataforma entera; un
 * {@code dueno} manda solo en <strong>su</strong> negocio y <strong>no</strong> puede repartir roles de
 * plataforma ({@code admin}, {@code operador}, {@code cobranza}, {@code soporte}). Un rol que no es de
 * negocio —{@code repartidor}, {@code transportista}, {@code cliente}— no tiene negocio del que ser
 * dueño, así que solo lo gestiona un admin.</p>
 *
 * <p><strong>Lo que recibe es lo que concede permisos:</strong> la colección de asignaciones
 * <em>vigentes</em> de quien pide (estado {@code ACTIVO} y dentro de su ventana). La política vuelve a
 * comprobar {@link AsignacionDeRol#estaVigente(Instant)} para no confiar en que quien la llama filtró
 * bien: una asignación vencida no autoriza nada.</p>
 */
public final class ReglasDeAsignacionDeRoles {

    private ReglasDeAsignacionDeRoles() {
    }

    /**
     * Regla 1: nadie se da un rol a sí mismo.
     *
     * <p>Se comprueba <strong>antes</strong> que el permiso: aunque quien pide sea el dueño del negocio
     * —y pudiera dárselo a otra persona—, sobre sí mismo no puede. El error es
     * {@link NoPuedesAsignarteEseRol} (409), no un 403: el permiso puede estar bien y aun así la
     * operación es un conflicto con la propia identidad.</p>
     */
    public static void exigirQueNadieSeAsigneASiMismo(UsuarioId quienPide, UsuarioId destinatario) {
        exigir(quienPide, "Quien pide el cambio de rol es obligatorio");
        exigir(destinatario, "La persona a la que se le da el rol es obligatoria");
        if (quienPide.equals(destinatario)) {
            throw new NoPuedesAsignarteEseRol(
                    "No puedes asignarte un rol a ti mismo: pídeselo a otra persona con permiso");
        }
    }

    /**
     * Reglas 2 y 3: ¿puede esta persona gestionar los roles de ese ámbito?
     *
     * @param negocioId        {@code null} = ámbito de plataforma; con valor = roles de ese negocio
     * @param rolesDeQuienPide asignaciones vigentes de quien pide, tal como las devuelve el repositorio
     * @throws SinPermisoParaAsignar si no es admin ni, cuando hay negocio, dueño de ese negocio
     */
    public static void exigirPuedeGestionar(UsuarioId quienPide,
                                            UUID negocioId,
                                            Collection<AsignacionDeRol> rolesDeQuienPide,
                                            Instant ahora) {
        exigir(quienPide, "Quien pide el cambio de rol es obligatorio");
        exigir(ahora, "La fecha de la consulta es obligatoria");
        if (esAdministrador(rolesDeQuienPide, ahora)) {
            return;
        }
        if (negocioId != null && esDuenoDe(rolesDeQuienPide, negocioId, ahora)) {
            return;
        }
        throw new SinPermisoParaAsignar(negocioId == null
                ? "Solo un administrador puede gestionar los roles de la plataforma"
                : "Solo el dueño de ese negocio o un administrador pueden gestionar sus roles");
    }

    /**
     * Una persona solo se da de baja a sí misma, salvo que sea admin (docs/50 §4: la baja voluntaria
     * existe; la forzada la ejecuta el admin).
     *
     * @throws SinPermiso si intenta dar de baja a otra persona sin ser administrador
     */
    public static void exigirPuedeDarDeBaja(UsuarioId quienPide,
                                            UsuarioId afectado,
                                            Collection<AsignacionDeRol> rolesDeQuienPide,
                                            Instant ahora) {
        exigir(quienPide, "Quien pide la baja es obligatorio");
        exigir(afectado, "La persona que se da de baja es obligatoria");
        exigir(ahora, "La fecha de la baja es obligatoria");
        if (quienPide.equals(afectado) || esAdministrador(rolesDeQuienPide, ahora)) {
            return;
        }
        throw new SinPermiso("Solo un administrador puede dar de baja a otra persona");
    }

    /** Tiene un rol {@code ADMIN} vigente: manda sobre toda la plataforma (docs/43 §1). */
    public static boolean esAdministrador(Collection<AsignacionDeRol> roles, Instant ahora) {
        return tieneRolVigente(roles, Rol.ADMIN, null, ahora);
    }

    /** Tiene el rol {@code DUENO} vigente <strong>de ese</strong> negocio y no de otro. */
    public static boolean esDuenoDe(Collection<AsignacionDeRol> roles, UUID negocioId, Instant ahora) {
        return negocioId != null && tieneRolVigente(roles, Rol.DUENO, negocioId, ahora);
    }

    /**
     * ¿Hay una asignación de ese rol, vigente, en ese ámbito exacto? El ámbito se compara por
     * {@link UUID} y no por nombre: ser dueño de un negocio no autoriza en otro (docs/42 §2: se ve
     * hacia abajo, nunca al lado).
     */
    private static boolean tieneRolVigente(Collection<AsignacionDeRol> roles, Rol buscado,
                                           UUID negocioId, Instant ahora) {
        if (roles == null || ahora == null) {
            return false;
        }
        for (AsignacionDeRol asignacion : roles) {
            if (asignacion.rol() == buscado
                    && asignacion.estaVigente(ahora)
                    && Objects.equals(asignacion.negocioId().orElse(null), negocioId)) {
                return true;
            }
        }
        return false;
    }

    /** Dato obligatorio ausente: error de dominio en español, nunca NullPointerException. */
    private static void exigir(Object valor, String mensaje) {
        if (valor == null) {
            throw new TransicionInvalida(mensaje);
        }
    }
}
