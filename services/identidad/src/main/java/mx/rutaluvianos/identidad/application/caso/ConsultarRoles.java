package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.identidad.application.dto.RolAsignado;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.domain.politica.ReglasDeAsignacionDeRoles;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Ver los roles que conceden permisos ahora mismo (docs/69 §7, §9 paso 5).
 *
 * <p>Dos preguntas distintas, con dos permisos distintos:</p>
 *
 * <ul>
 *   <li>{@link #mios(UsuarioId)} — {@code GET /v1/usuarios/yo/roles}: lo del propio usuario. No exige
 *       nada más que estar autenticado, porque son sus datos; alimenta {@code puedeVender} en la
 *       app.</li>
 *   <li>{@link #deUnNegocio(UUID, UsuarioId)} — {@code GET /v1/negocios/{negocioId}/roles}: quién
 *       manda en ese negocio. Solo el dueño de <strong>ese</strong> negocio o un admin
 *       ({@link ReglasDeAsignacionDeRoles}).</li>
 * </ul>
 *
 * <p><strong>Solo vigentes:</strong> el repositorio devuelve las asignaciones {@code ACTIVO} ya
 * empezadas y no vencidas. Un rol revocado no aparece: la lista dice lo que la persona puede hacer hoy,
 * no el histórico (ese se audita en la tabla, docs/69 §6 regla 7).</p>
 */
public final class ConsultarRoles {

    private final RepositorioRoles roles;
    private final Reloj reloj;

    public ConsultarRoles(RepositorioRoles roles, Reloj reloj) {
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
    }

    /** Los roles vigentes de esa persona, en cualquier ámbito. */
    public List<RolAsignado> mios(UsuarioId usuarioId) {
        Objects.requireNonNull(usuarioId, "El usuario de la consulta es obligatorio");
        return roles.vigentesDe(usuarioId, reloj.ahora()).stream()
                .map(RolAsignado::de)
                .toList();
    }

    /**
     * Los roles vigentes de un negocio: quién es dueño, encargado o empleado ahí.
     *
     * @param negocioId negocio que se quiere mirar; obligatorio
     * @param quienPide quien consulta; tiene que ser dueño de ese negocio o admin
     * @throws mx.rutaluvianos.identidad.domain.error.SinPermisoParaAsignar si no lo es
     */
    public List<RolAsignado> deUnNegocio(UUID negocioId, UsuarioId quienPide) {
        Objects.requireNonNull(negocioId, "El negocio de la consulta es obligatorio");
        Objects.requireNonNull(quienPide, "Quien consulta es obligatorio");
        Instant ahora = reloj.ahora();

        ReglasDeAsignacionDeRoles.exigirPuedeGestionar(
                quienPide, negocioId, roles.vigentesDe(quienPide, ahora), ahora);

        return roles.deUnNegocio(negocioId, ahora).stream()
                .map(RolAsignado::de)
                .toList();
    }
}
