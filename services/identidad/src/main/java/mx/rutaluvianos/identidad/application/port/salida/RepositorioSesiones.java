package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Instant;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.valor.FamiliaDeSesiones;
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

    /**
     * Cierra todas las sesiones vigentes de una persona <strong>menos una</strong>: la que acaba de
     * cambiar su contraseña conserva la suya (docs/85 W4, decisión 269). Las demás personas no se tocan.
     */
    void revocarTodasMenos(UsuarioId usuarioId, SesionId conservar, Instant ahora);

    Optional<Sesion> buscarPorId(SesionId id);

    /**
     * Revoca <strong>todas las sesiones vivas de una familia</strong> (docs/71 §2.3 y §2.4).
     *
     * <p>Es la respuesta al reuso de un refresco ya rotado: si alguien copio el token, no basta con
     * rechazar esa peticion; la cadena completa muere y la persona tendra que volver a entrar. Se
     * hace en una sola escritura para que no quede ningun eslabon vivo si algo falla.</p>
     *
     * @param familia familia de refrescos del login original
     * @param ahora   fecha de la revocacion; las ya revocadas conservan su fecha
     */
    void revocarFamilia(FamiliaDeSesiones familia, Instant ahora);
}
