package mx.rutaluvianos.catalogo.application.soporte;

import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;

/**
 * Lo mismo que {@link OperacionAuditadaDeAdministracion} pero para una decisión del admin sobre UN negocio (aprobar,
 * rechazar, suspender, reactivar, autorizar una categoría): la transacción fija al administrador y, además, el negocio
 * activo. Misma regla: <strong>sin rastro no hay operación</strong> y un rechazo también deja rastro.
 */
public interface OperacionAuditadaDeAdministracionDeNegocio {

    /**
     * @param autorizacion   comprobación de permisos; corre antes de abrir la transacción y lanza el rechazo
     * @param negocioId      el negocio sobre el que se decide (negocio activo de la transacción)
     * @param operacion      lo que se hace; todo lo que escriba queda atado a la auditoría
     * @param alTerminarBien arma el evento de éxito a partir del resultado
     * @param alSerRechazada arma el evento {@code NEGADO}; si devuelve {@code null} no se escribe fila de rechazo
     * @throws AuditoriaNoRegistrada si no se pudo escribir la auditoría de un éxito (la operación se deshace)
     * @throws ErrorDominio          el rechazo de la operación, sin cambios
     */
    <T> T ejecutar(Runnable autorizacion, UUID negocioId, Supplier<T> operacion,
            Function<T, EventoDeAuditoria> alTerminarBien, Function<ErrorDominio, EventoDeAuditoria> alSerRechazada);
}
