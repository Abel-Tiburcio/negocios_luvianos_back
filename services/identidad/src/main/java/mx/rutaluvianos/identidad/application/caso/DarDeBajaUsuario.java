package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.error.UsuarioNoEncontrado;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.ReglasDeAsignacionDeRoles;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Dar de baja una cuenta <strong>y quitarle sus roles en la misma transacción</strong> (docs/69 §6
 * regla 8, §9 paso 5).
 *
 * <p>La baja ya existía en el agregado ({@link Usuario#darDeBaja(String, Instant)}), pero por sí sola
 * dejaba una ventana: la persona quedaba {@code BAJA} mientras sus filas de rol seguían {@code ACTIVO}.
 * Otra consulta que solo mire roles —o un {@code puedeVender} mal calculado— seguiría viendo permisos
 * de alguien que ya no está. Aquí se cierran las dos cosas a la vez, o no se cierra ninguna:</p>
 *
 * <ol>
 *   <li>{@link RepositorioRoles#revocarTodasDe(UsuarioId, Instant)} pasa a {@code REVOCADO} cada rol
 *       vigente (regla 7: con su {@code hasta}, sin borrar).</li>
 *   <li>{@code darDeBaja} anonimiza nombre y teléfono, marca {@code BAJA} y emite
 *       {@code UsuarioDadoDeBaja}.</li>
 *   <li>Las dos escrituras van dentro de {@link Transaccion}: si falla la segunda, la primera no
 *       queda; el evento se publica <strong>después</strong> del commit (docs/56 §11.1).</li>
 * </ol>
 *
 * <p><strong>Quién puede:</strong> la propia persona (baja voluntaria, docs/50 §4) o un admin. El
 * panel de administración que llamará a este caso no entra en 7a; la regla se aplica igual para que
 * nadie tenga que recordarla después ({@link ReglasDeAsignacionDeRoles#exigirPuedeDarDeBaja}).</p>
 */
public final class DarDeBajaUsuario {

    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final Reloj reloj;
    private final PublicadorEventos publicador;
    private final Transaccion transaccion;

    public DarDeBajaUsuario(RepositorioUsuarios usuarios,
                            RepositorioRoles roles,
                            Reloj reloj,
                            PublicadorEventos publicador,
                            Transaccion transaccion) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.publicador = Objects.requireNonNull(publicador,
                "El publicador de eventos es obligatorio");
        this.transaccion = Objects.requireNonNull(transaccion, "La transacción es obligatoria");
    }

    /**
     * @param quienPide quién pide la baja: la propia persona o un admin
     * @param afectado  cuenta que se da de baja
     * @param motivo    motivo obligatorio (el agregado lo exige)
     * @throws UsuarioNoEncontrado      si la cuenta no existe
     * @throws mx.rutaluvianos.identidad.domain.error.SinPermiso si no es la propia persona ni admin
     * @throws mx.rutaluvianos.identidad.domain.error.TransicionInvalida si ya estaba de baja
     */
    public void ejecutar(UsuarioId quienPide, UsuarioId afectado, String motivo) {
        Objects.requireNonNull(quienPide, "Quien pide la baja es obligatorio");
        Objects.requireNonNull(afectado, "La cuenta que se da de baja es obligatoria");
        Instant ahora = reloj.ahora();

        Usuario usuario = usuarios.buscarPorId(afectado).orElseThrow(UsuarioNoEncontrado::new);
        ReglasDeAsignacionDeRoles.exigirPuedeDarDeBaja(
                quienPide, afectado, roles.vigentesDe(quienPide, ahora), ahora);

        transaccion.ejecutar(() -> {
            roles.revocarTodasDe(afectado, ahora);
            usuario.darDeBaja(motivo, ahora);
            usuarios.guardar(usuario);
            return null;
        });

        publicador.publicar(usuario.tomarEventos());
    }
}
