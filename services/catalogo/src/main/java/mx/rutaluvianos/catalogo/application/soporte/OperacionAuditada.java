package mx.rutaluvianos.catalogo.application.soporte;

import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;

/**
 * Corre una operación sensible de un negocio junto con su auditoría, con una sola regla: <strong>sin
 * rastro no hay operación</strong>, y <strong>un rechazo también deja rastro</strong>.
 *
 * <ul>
 *   <li><strong>Sale bien:</strong> la operación y su fila de auditoría se confirman juntas o no se
 *       confirma ninguna. Si escribir la auditoría falla, la operación se deshace y se lanza
 *       {@link AuditoriaNoRegistrada}.</li>
 *   <li><strong>La rechaza el negocio</strong> ({@link ErrorDominio}: sin permiso, negocio inexistente):
 *       no deja nada, pero queda una fila {@code negado} en otra transacción. El rechazo original se
 *       vuelve a lanzar tal cual.</li>
 *   <li><strong>Falla otra cosa:</strong> no se audita como «negado»; la excepción sigue su camino.</li>
 * </ul>
 */
public interface OperacionAuditada {

    /**
     * @param autorizacion   comprobación de permisos; corre <strong>antes</strong> de abrir la transacción del
     *                       negocio (no se toca el negocio de nadie sin permiso) y lanza el rechazo si procede
     * @param negocioId      negocio activo de la transacción (el que fija el aislamiento)
     * @param operacion      lo que se hace; todo lo que escriba queda atado a la auditoría
     * @param alTerminarBien arma el evento de éxito a partir del resultado
     * @param alSerRechazada arma el evento {@code NEGADO} a partir del rechazo; si devuelve {@code null}
     *                       no se escribe fila de rechazo
     * @throws AuditoriaNoRegistrada si no se pudo escribir la auditoría de un éxito
     * @throws ErrorDominio          el rechazo de la operación, sin cambios
     */
    <T> T ejecutar(Runnable autorizacion, UUID negocioId, Supplier<T> operacion,
            Function<T, EventoDeAuditoria> alTerminarBien,
            Function<ErrorDominio, EventoDeAuditoria> alSerRechazada);
}
