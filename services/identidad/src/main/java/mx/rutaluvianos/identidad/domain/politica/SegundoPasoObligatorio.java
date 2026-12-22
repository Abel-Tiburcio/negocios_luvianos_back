package mx.rutaluvianos.identidad.domain.politica;

import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;

/**
 * Quién necesita el segundo paso (decisión 64, 231; docs/83 S1 y S2): el admin y el personal de
 * plataforma. El resto de los roles no cambia en nada.
 *
 * <p>La lista es <strong>cerrada y explícita</strong> (no «todo rol de ámbito PLATAFORMA») para que
 * un rol nuevo no quede exento ni obligado por accidente: añadirlo aquí es una decisión.</p>
 */
public final class SegundoPasoObligatorio {

    private static final Set<Rol> ROLES = Set.copyOf(
            EnumSet.of(Rol.ADMIN, Rol.OPERADOR, Rol.SOPORTE, Rol.COBRANZA));

    private SegundoPasoObligatorio() {
    }

    public static Set<Rol> roles() {
        return ROLES;
    }

    public static boolean exige(Rol rol) {
        return rol != null && ROLES.contains(rol);
    }

    /** Variante para el claim {@code rol} del token: {@code admin}, {@code operador}, etc. */
    public static boolean exigeElCodigo(String codigoDeRol) {
        return Rol.buscar(codigoDeRol).filter(SegundoPasoObligatorio::exige).isPresent();
    }

    /** {@code true} si alguna de las asignaciones vigentes ahora es de un rol que lo exige. */
    public static boolean aplicaA(Collection<AsignacionDeRol> asignaciones, Instant ahora) {
        if (asignaciones == null || ahora == null) {
            return false;
        }
        return asignaciones.stream()
                .anyMatch(asignacion -> exige(asignacion.rol()) && asignacion.estaVigente(ahora));
    }
}
