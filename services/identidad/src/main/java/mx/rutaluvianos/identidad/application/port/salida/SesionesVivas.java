package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Instant;
import java.util.List;

import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Puerto de salida para saber <strong>qué sesiones de una persona siguen vivas</strong> (docs/69
 * §9 bis, decisión 197).
 *
 * <p>Es la pieza que hacía falta para que quitar un rol surta efecto <strong>en el acto</strong>: un
 * JWT se valida por firma y no pregunta a nadie, así que el claim {@code rol} seguiría diciendo
 * {@code ENCARGADO} hasta que venciera el acceso. Al revocar un rol se buscan los {@code sid} vivos de
 * esa persona y se meten en la lista negra de la decisión 194.</p>
 *
 * <p><strong>No se añadió a {@link RepositorioSesiones} a propósito</strong> (decisión 180): aquel
 * puerto se declara por lo que el núcleo necesita de una sesión —guardarla, buscarla, cerrarla— y esta
 * pregunta es otra cosa: «dame los identificadores vivos de alguien para matarlos». Un puerto aparte,
 * con un método, deja claro quién lo usa ({@code RevocarRol}) y no engorda la interfaz que ya usan
 * cinco casos de uso.</p>
 *
 * <p>Solo devuelve identificadores: el {@code sid} es lo único que necesita la lista negra. Ni el hash
 * del refresco ni la IP salen de aquí.</p>
 */
public interface SesionesVivas {

    /**
     * Los {@code sid} de las sesiones de esa persona que en este instante siguen sirviendo: no
     * revocadas y no vencidas.
     *
     * @param usuarioId de quién son las sesiones
     * @param ahora     instante de la consulta; una sesión vencida ya no hay que matarla
     * @return lista vacía si la persona no tiene sesiones abiertas; nunca {@code null}
     */
    List<SesionId> vivasDe(UsuarioId usuarioId, Instant ahora);
}
