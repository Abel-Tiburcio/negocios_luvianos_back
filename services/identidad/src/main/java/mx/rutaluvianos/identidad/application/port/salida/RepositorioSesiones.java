package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Instant;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Puerto de salida para guardar y buscar sesiones (docs/55 seccion 4, tabla {@code sesion} de
 * docs/39 seccion 4.1). Lo implementa {@code adapter/out/persistencia}.
 *
 * <p>La busqueda es <strong>por el hash</strong> del token: el token en claro nunca se guarda, asi
 * que la base no lo conoce (docs/55 seccion 7).</p>
 */
public interface RepositorioSesiones {

    void guardar(Sesion sesion);

    Optional<Sesion> buscarPorTokenHash(String tokenHash);

    /**
     * Cierra todas las sesiones vigentes de una persona. Se usa al cambiar la contrasena
     * (docs/39 seccion 4.1); cerrar una sola sesion es {@link Sesion#revocar(Instant)} mas
     * {@link #guardar(Sesion)}.
     */
    void revocarTodasDe(UsuarioId usuarioId, Instant ahora);

    Optional<Sesion> buscarPorId(SesionId id);
}
