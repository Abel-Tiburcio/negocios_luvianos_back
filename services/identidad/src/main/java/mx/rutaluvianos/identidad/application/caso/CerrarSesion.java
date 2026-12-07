package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.ResultadoCierre;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.error.SesionRevocada;

/**
 * CU-05: cerrar la sesion que viaja en el token (docs/55 seccion 6, docs/70 §1).
 *
 * <p>Desde la decision 192 se cierra <strong>por identificador de sesion</strong>, no por el token
 * en claro: el acceso es un JWT que no se guarda en ninguna tabla y lo que este caso de uso revoca
 * es el <strong>refresco</strong> (la fila de {@code sesion}). El {@code sid} del claim lo pone el
 * adaptador REST; aqui no se ve ningun token.</p>
 *
 * <p><strong>Consecuencia documentada:</strong> el JWT de acceso sigue sirviendo hasta que vence
 * (15 min en produccion, docs/70 §1 y §9). Revocarlo antes exigiria una lista negra por {@code jti},
 * que es una deuda abierta; lo que muere al instante es la posibilidad de renovarlo.</p>
 *
 * <p>Cerrar dos veces no es un fallo: si la sesion no existe o ya estaba revocada, la salida es la
 * misma que un cierre real. Asi la pantalla no sirve para averiguar si un token era valido. Una
 * sesion <strong>vencida</strong> si se avisa ({@code SesionVencida}): existio y la persona debe
 * volver a entrar. No cierra las demas sesiones de la persona: eso es
 * {@link mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones#revocarTodasDe} y lo usara
 * el cambio de contrasena.</p>
 */
public final class CerrarSesion {

    private final RepositorioSesiones sesiones;
    private final Reloj reloj;

    public CerrarSesion(RepositorioSesiones sesiones, Reloj reloj) {
        this.sesiones = Objects.requireNonNull(sesiones, "El repositorio de sesiones es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
    }

    /**
     * Revoca el refresco de esa sesion.
     *
     * @param sesionId sesion del token autenticado ({@code sid}); {@code null} sale neutro
     */
    public ResultadoCierre ejecutar(SesionId sesionId) {
        Instant ahora = reloj.ahora();

        // 1. Sin sesion o sin fila: nada que cerrar y nada que revelar.
        Optional<Sesion> encontrada = buscar(sesionId);
        if (encontrada.isEmpty()) {
            return new ResultadoCierre(true);
        }

        // 2. Una sesion ya revocada sale neutro; una vencida si avisa (docs/55 seccion 6).
        Sesion sesion = encontrada.get();
        try {
            sesion.exigirVigente(ahora);
        } catch (SesionRevocada yaCerrada) {
            return new ResultadoCierre(true);
        }

        // 3. Se cierra y se guarda: el refresco deja de servir de inmediato.
        sesion.revocar(ahora);
        sesiones.guardar(sesion);
        return new ResultadoCierre(true);
    }

    /** Una sesion sin identificador no puede corresponder a ninguna fila. */
    private Optional<Sesion> buscar(SesionId sesionId) {
        if (sesionId == null) {
            return Optional.empty();
        }
        return sesiones.buscarPorId(sesionId);
    }
}
