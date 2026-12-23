package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeLimitesDePlan;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;

/**
 * El admin fija los límites del plan de un negocio mientras {@code pagos} no exista (docs/84 K5; docs/88 P14). Exige admin con
 * segundo paso, nunca sobre un negocio propio, valores enteros de 0 o más (o {@code null}: sin límite) y deja rastro con el
 * antes y el después. Es un reemplazo completo. {@code version} es opcional: si se manda, debe ser la vigente.
 */
public interface FijarLimitesDePlan {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.SinPermisoDeAdministracion si no es admin
     * @throws mx.rutaluvianos.catalogo.domain.error.SegundoPasoRequerido        si no pasó el segundo paso
     * @throws mx.rutaluvianos.catalogo.domain.error.DecisionSobreNegocioPropio  si el negocio es suyo
     * @throws mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado         si no existe
     */
    LimiteDePlan ejecutar(ContextoDeLlamada contexto, UUID negocioId, SolicitudDeLimitesDePlan solicitud, Long version);
}
