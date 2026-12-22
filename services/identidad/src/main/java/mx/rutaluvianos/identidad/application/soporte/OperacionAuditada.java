package mx.rutaluvianos.identidad.application.soporte;

import java.util.function.Function;
import java.util.function.Supplier;

import mx.rutaluvianos.identidad.domain.error.ErrorDominio;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;

/**
 * Corre una operacion sensible junto con su auditoria, con una sola regla: <strong>sin rastro no
 * hay operacion</strong> (decision 254) y <strong>un rechazo tambien deja rastro</strong>
 * (docs/83, U1, U2 y U5).
 *
 * <ul>
 *   <li><strong>Sale bien:</strong> la operacion y su fila de auditoria se confirman juntas o no
 *       se confirma ninguna. Si escribir la auditoria falla, la operacion se deshace y se lanza
 *       {@link AuditoriaNoRegistrada}.</li>
 *   <li><strong>La rechaza el negocio</strong> ({@link ErrorDominio}: sin permiso, codigo malo):
 *       la operacion no deja nada, pero queda una fila con {@code resultado = negado}, escrita en
 *       otra transaccion para que el rechazo no la arrastre. El rechazo original se vuelve a
 *       lanzar tal cual.</li>
 *   <li><strong>Falla otra cosa</strong> (un error tecnico): no se audita como «negado», porque no
 *       fue un rechazo; la excepcion sigue su camino.</li>
 * </ul>
 */
public interface OperacionAuditada {

    /**
     * @param operacion      lo que se hace; todo lo que escriba queda atado a la auditoria
     * @param alTerminarBien arma el evento de exito a partir del resultado de la operacion
     * @param alSerRechazada arma el evento {@code NEGADO} a partir del rechazo del dominio; si devuelve
     *                       {@code null} no se escribe ninguna fila de rechazo
     * @param <T>            tipo del resultado
     * @return lo que devolvio {@code operacion}
     * @throws AuditoriaNoRegistrada si no se pudo escribir la auditoria de un exito (la operacion
     *                               queda deshecha)
     * @throws ErrorDominio          el rechazo de la operacion, sin cambios
     */
    <T> T ejecutar(Supplier<T> operacion,
            Function<T, EventoDeAuditoria> alTerminarBien,
            Function<ErrorDominio, EventoDeAuditoria> alSerRechazada);
}
