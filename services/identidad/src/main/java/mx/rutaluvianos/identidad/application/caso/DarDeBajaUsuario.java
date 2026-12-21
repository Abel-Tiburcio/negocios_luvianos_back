package mx.rutaluvianos.identidad.application.caso;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.application.port.salida.SesionesVivas;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.error.UsuarioNoEncontrado;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.ReglasDeAsignacionDeRoles;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Dar de baja una cuenta, <strong>quitarle sus roles y cerrar sus sesiones vivas en la misma
 * transacción</strong> (docs/69 §6 regla 8, §9 paso 5, decisión 204).
 *
 * <p>La baja ya existía en el agregado ({@link Usuario#darDeBaja(String, Instant)}), pero por sí sola
 * dejaba una ventana: la persona quedaba {@code BAJA} mientras sus filas de rol seguían {@code ACTIVO}.
 * Otra consulta que solo mire roles —o un {@code puedeVender} mal calculado— seguiría viendo permisos
 * de alguien que ya no está. Y esa no era la única ventana: quien acababa de ser dado de baja
 * conservaba su access token sirviendo, con los roles viejos dentro del claim, hasta que venciera
 * —15 minutos en producción y 12 horas en {@code qa}— (decisión 204). Aquí se cierran todas las
 * puertas a la vez, o no se cierra ninguna:</p>
 *
 * <ol>
 *   <li><strong>Decisión 204</strong> — se buscan los {@code sid} de las sesiones vivas de la persona
 *       ({@link SesionesVivas}) y se meten en la lista negra ({@link SesionesRevocadas}) hasta
 *       {@code ahora + vigenciaDelAcceso}, igual que hace {@link RevocarRol} al quitar un rol
 *       (decisión 197).</li>
 *   <li><strong>Regla 7</strong> — {@link RepositorioRoles#revocarTodasDe(UsuarioId, Instant)} pasa a
 *       {@code REVOCADO} cada rol vigente (con su {@code hasta}, sin borrar).</li>
 *   <li>{@code darDeBaja} anonimiza nombre y teléfono, marca {@code BAJA} y emite
 *       {@code UsuarioDadoDeBaja}.</li>
 *   <li>Las tres escrituras van dentro de {@link Transaccion}: si falla la siguiente, la anterior no
 *       queda; el evento se publica <strong>después</strong> del commit (docs/56 §11.1). La lista
 *       negra es en memoria y no participa del commit —si la transacción revierte, quedan sesiones
 *       cerradas de más, que es el lado seguro del error: nadie conserva un permiso que ya no tiene— y
 *       la deuda de pasarla a Redis con más de una instancia ya está anotada (docs/69 §10).</li>
 * </ol>
 *
 * <p>Si la persona no tiene sesiones vivas, la lista de {@code sid} viene vacía y el caso hace lo
 * mismo que antes: no falla.</p>
 *
 * <p><strong>Quién puede:</strong> la propia persona (baja voluntaria, docs/50 §4) o un admin. El
 * panel de administración que llamará a este caso no entra en 7a; la regla se aplica igual para que
 * nadie tenga que recordarla después ({@link ReglasDeAsignacionDeRoles#exigirPuedeDarDeBaja}).</p>
 */
public final class DarDeBajaUsuario {

    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final SesionesVivas sesionesVivas;
    private final SesionesRevocadas revocadas;
    private final Reloj reloj;
    private final PublicadorEventos publicador;
    private final Transaccion transaccion;
    private final Duration vigenciaDelAcceso;

    /**
     * @param vigenciaDelAcceso cuánto tiempo hay que recordar cada {@code sid} en la lista negra: hasta
     *                          cuando habría vivido el acceso que se emitió con él (15 min; 12 h en
     *                          {@code qa})
     */
    public DarDeBajaUsuario(RepositorioUsuarios usuarios,
                            RepositorioRoles roles,
                            SesionesVivas sesionesVivas,
                            SesionesRevocadas revocadas,
                            Reloj reloj,
                            PublicadorEventos publicador,
                            Transaccion transaccion,
                            Duration vigenciaDelAcceso) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.sesionesVivas = Objects.requireNonNull(sesionesVivas,
                "El listado de sesiones vivas es obligatorio");
        this.revocadas = Objects.requireNonNull(revocadas,
                "La lista de sesiones revocadas es obligatoria");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.publicador = Objects.requireNonNull(publicador,
                "El publicador de eventos es obligatorio");
        this.transaccion = Objects.requireNonNull(transaccion, "La transacción es obligatoria");
        Objects.requireNonNull(vigenciaDelAcceso, "La vigencia del acceso es obligatoria");
        if (vigenciaDelAcceso.isZero() || vigenciaDelAcceso.isNegative()) {
            throw new IllegalArgumentException(
                    "La vigencia del acceso tiene que ser mayor que cero: %s".formatted(vigenciaDelAcceso));
        }
        this.vigenciaDelAcceso = vigenciaDelAcceso;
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
            List<SesionId> vivas = sesionesVivas.vivasDe(afectado, ahora);
            for (SesionId sesion : vivas) {
                revocadas.revocar(sesion, ahora.plus(vigenciaDelAcceso));
            }
            roles.revocarTodasDe(afectado, ahora);
            usuario.darDeBaja(motivo, ahora);
            usuarios.guardar(usuario);
            return null;
        });

        publicador.publicar(usuario.tomarEventos());
    }
}
