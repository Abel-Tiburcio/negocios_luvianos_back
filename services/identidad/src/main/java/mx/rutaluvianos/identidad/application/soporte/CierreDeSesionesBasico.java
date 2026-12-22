package mx.rutaluvianos.identidad.application.soporte;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.application.port.salida.SesionesVivas;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Implementación de {@link CierreDeSesiones} con los puertos que ya usan {@code RevocarRol} y
 * {@code DarDeBajaUsuario} (decisión 204): {@code SesionesVivas} para saber qué {@code sid} siguen vivos,
 * {@code RepositorioSesiones} para matar el refresco y {@code SesionesRevocadas} para matar el acceso.
 */
public final class CierreDeSesionesBasico implements CierreDeSesiones {

    private final RepositorioSesiones sesiones;
    private final SesionesVivas sesionesVivas;
    private final SesionesRevocadas revocadas;
    private final Duration vigenciaDelAcceso;

    /**
     * @param vigenciaDelAcceso cuánto recordar cada {@code sid} en la lista negra: hasta cuando habría
     *                          vivido su acceso (el mismo {@code acceso-ttl} de siempre)
     */
    public CierreDeSesionesBasico(RepositorioSesiones sesiones, SesionesVivas sesionesVivas,
            SesionesRevocadas revocadas, Duration vigenciaDelAcceso) {
        this.sesiones = Objects.requireNonNull(sesiones, "El repositorio de sesiones es obligatorio");
        this.sesionesVivas = Objects.requireNonNull(sesionesVivas, "El listado de sesiones vivas es obligatorio");
        this.revocadas = Objects.requireNonNull(revocadas, "La lista de sesiones revocadas es obligatoria");
        Objects.requireNonNull(vigenciaDelAcceso, "La vigencia del acceso es obligatoria");
        if (vigenciaDelAcceso.isZero() || vigenciaDelAcceso.isNegative()) {
            throw new IllegalArgumentException(
                    "La vigencia del acceso tiene que ser mayor que cero: %s".formatted(vigenciaDelAcceso));
        }
        this.vigenciaDelAcceso = vigenciaDelAcceso;
    }

    @Override
    public List<SesionId> cerrarEnLaBase(UsuarioId usuarioId, SesionId conservar, Instant ahora) {
        Objects.requireNonNull(usuarioId, "La persona es obligatoria");
        Objects.requireNonNull(ahora, "La fecha es obligatoria");
        List<SesionId> vivas = sesionesVivas.vivasDe(usuarioId, ahora).stream()
                .filter(sesion -> !sesion.equals(conservar))
                .toList();
        if (conservar == null) {
            sesiones.revocarTodasDe(usuarioId, ahora);
        } else {
            sesiones.revocarTodasMenos(usuarioId, conservar, ahora);
        }
        return vivas;
    }

    @Override
    public void cortarAccesos(List<SesionId> cerradas, Instant ahora) {
        Objects.requireNonNull(cerradas, "Las sesiones cerradas son obligatorias");
        Objects.requireNonNull(ahora, "La fecha es obligatoria");
        for (SesionId sesion : cerradas) {
            revocadas.revocar(sesion, ahora.plus(vigenciaDelAcceso));
        }
    }
}
