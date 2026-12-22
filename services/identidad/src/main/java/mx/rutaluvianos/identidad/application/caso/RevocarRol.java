package mx.rutaluvianos.identidad.application.caso;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.application.port.salida.SesionesVivas;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.identidad.domain.estado.EstadoRol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.politica.ReglasDeAsignacionDeRoles;
import mx.rutaluvianos.identidad.domain.politica.SegundoPasoObligatorio;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Quitar un rol (docs/69 §7 {@code DELETE /v1/roles/{id}}, §9 paso 5) y <strong>matar la sesión en el
 * acto</strong> (§9 bis, decisión 197).
 *
 * <p>Hace dos cosas, y la segunda es la que justifica este caso:</p>
 *
 * <ol>
 *   <li><strong>Regla 7</strong> — el rol pasa a {@code REVOCADO} con su {@code hasta}. No se borra:
 *       queda el rastro de quién podía qué y hasta cuándo. Lo decide el agregado con
 *       {@link AsignacionDeRol#revocar(Instant)}, en una sola escritura.</li>
 *   <li><strong>Decisión 197</strong> — se buscan los {@code sid} de las sesiones vivas de esa persona
 *       ({@link SesionesVivas}) y se meten en la lista negra ({@link SesionesRevocadas}). Sin esto, el
 *       JWT del ex-encargado seguiría diciendo {@code ENCARGADO} hasta vencer: 15 minutos en producción
 *       y 12 horas en {@code qa}.</li>
 * </ol>
 *
 * <p><strong>Misma transacción:</strong> el cambio de estado y el cierre de sesiones van dentro de
 * {@link Transaccion}. La lista negra es en memoria y no participa del commit —si la transacción
 * revierte, quedan sesiones cerradas de más, que es el lado seguro del error: nadie conserva un permiso
 * que ya no tiene— y la deuda de pasarla a Redis con más de una instancia ya está anotada (docs/69
 * §10).</p>
 *
 * <p><strong>Idempotente:</strong> si la asignación no existe, el {@code DELETE} responde 204 sin hacer
 * nada; si ya estaba revocada, tampoco. Quien repite el cierre obtiene el mismo resultado y la pantalla
 * no sirve para averiguar qué identificadores existen.</p>
 *
 * <p><strong>Permisos:</strong> solo el dueño de ese negocio o un admin, igual que para dar el rol
 * ({@link ReglasDeAsignacionDeRoles}). Un rol de plataforma solo lo revoca un admin.</p>
 */
public final class RevocarRol {

    private final RepositorioRoles roles;
    private final SesionesVivas sesionesVivas;
    private final SesionesRevocadas revocadas;
    private final Reloj reloj;
    private final Transaccion transaccion;
    private final Duration vigenciaDelAcceso;

    /**
     * @param vigenciaDelAcceso cuánto tiempo hay que recordar cada {@code sid} en la lista negra: hasta
     *                          cuando habría vivido el acceso que se emitió con él (15 min; 12 h en
     *                          {@code qa})
     */
    public RevocarRol(RepositorioRoles roles,
                      SesionesVivas sesionesVivas,
                      SesionesRevocadas revocadas,
                      Reloj reloj,
                      Transaccion transaccion,
                      Duration vigenciaDelAcceso) {
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.sesionesVivas = Objects.requireNonNull(sesionesVivas,
                "El listado de sesiones vivas es obligatorio");
        this.revocadas = Objects.requireNonNull(revocadas,
                "La lista de sesiones revocadas es obligatoria");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.transaccion = Objects.requireNonNull(transaccion, "La transacción es obligatoria");
        Objects.requireNonNull(vigenciaDelAcceso, "La vigencia del acceso es obligatoria");
        if (vigenciaDelAcceso.isZero() || vigenciaDelAcceso.isNegative()) {
            throw new IllegalArgumentException(
                    "La vigencia del acceso tiene que ser mayor que cero: %s".formatted(vigenciaDelAcceso));
        }
        this.vigenciaDelAcceso = vigenciaDelAcceso;
    }

    /**
     * Revoca la asignación y cierra las sesiones vivas de su dueño.
     *
     * @param quienPide    quién ejecuta el {@code DELETE}; sale del token, no del cuerpo
     * @param asignacionId rol que se quiere quitar
     */
    public void ejecutar(UsuarioId quienPide, AsignacionDeRolId asignacionId, boolean conSegundoPaso) {
        Objects.requireNonNull(quienPide, "Quien pide revocar el rol es obligatorio");
        Objects.requireNonNull(asignacionId, "La asignación a revocar es obligatoria");
        Instant ahora = reloj.ahora();

        // Deny-by-default (docs/83 S22): lo que manda es la base, no el token (ver AsignarRol).
        if (!conSegundoPaso && SegundoPasoObligatorio.aplicaA(roles.vigentesDe(quienPide, ahora), ahora)) {
            throw new SegundoPasoRequerido();
        }

        Optional<AsignacionDeRol> hallada = roles.buscarPorId(asignacionId);
        if (hallada.isEmpty()) {
            return;
        }
        AsignacionDeRol asignacion = hallada.orElseThrow();

        ReglasDeAsignacionDeRoles.exigirPuedeGestionar(
                quienPide,
                asignacion.negocioId().orElse(null),
                roles.vigentesDe(quienPide, ahora),
                ahora);

        if (asignacion.estado() == EstadoRol.REVOCADO) {
            return;
        }

        List<SesionId> vivas = sesionesVivas.vivasDe(asignacion.usuarioId(), ahora);
        transaccion.ejecutar(() -> {
            asignacion.revocar(ahora);
            roles.guardar(asignacion);
            for (SesionId sesion : vivas) {
                revocadas.revocar(sesion, ahora.plus(vigenciaDelAcceso));
            }
            return null;
        });
    }
}
