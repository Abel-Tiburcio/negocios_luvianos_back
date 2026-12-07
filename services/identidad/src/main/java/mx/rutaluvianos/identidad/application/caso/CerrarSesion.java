package mx.rutaluvianos.identidad.application.caso;

import mx.rutaluvianos.identidad.application.soporte.HuellaDeToken;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.ResultadoCierre;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.error.SesionRevocada;

/**
 * CU-05: cerrar la sesion de ese token (docs/55 seccion 6).
 *
 * <p>Cerrar dos veces no es un fallo: si el token no existe o la sesion ya estaba revocada, la
 * salida es la misma que un cierre real. Asi la pantalla no sirve para averiguar si un token era
 * valido. Un token <strong>vencido</strong> si se avisa ({@code SesionVencida}): la sesion existe y
 * la persona debe volver a entrar. No cierra las demas sesiones de la persona: eso es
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

    public ResultadoCierre ejecutar(String tokenEnClaro) {
        Instant ahora = reloj.ahora();

        // 1. Sin token o sin fila: nada que cerrar y nada que revelar.
        Optional<Sesion> encontrada = buscar(tokenEnClaro);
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

        // 3. Se cierra y se guarda: el token deja de servir de inmediato.
        sesion.revocar(ahora);
        sesiones.guardar(sesion);
        return new ResultadoCierre(true);
    }

    /**
     * El adaptador busca por hash porque el token en claro nunca se guarda (docs/55 seccion 7).
     * Un token vacio no se hashea: no puede corresponder a ninguna sesion.
     */
    private Optional<Sesion> buscar(String tokenEnClaro) {
        if (tokenEnClaro == null || tokenEnClaro.isBlank()) {
            return Optional.empty();
        }
        return sesiones.buscarPorTokenHash(HuellaDeToken.de(tokenEnClaro));
    }
}
