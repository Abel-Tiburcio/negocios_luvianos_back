package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContadorDelPlan;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;

/**
 * Puerto de salida de los límites del plan (copia local mientras {@code pagos} no exista, K5). Se LEE con la transacción del
 * negocio; se ESCRIBE solo con la del administrador sobre ese negocio (la base lo exige).
 */
public interface RepositorioLimitesDePlan {

    /** Los límites del negocio activo; vacío si el admin todavía no los cargó. */
    Optional<LimiteDePlan> buscar(UUID negocioId);

    /** Guarda los límites de un negocio que no tenía. */
    void guardarNuevo(LimiteDePlan limite);

    /**
     * Guarda los cambios y devuelve los límites como quedaron (con su versión nueva).
     *
     * @throws mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada si otro admin los cambió a la vez
     */
    LimiteDePlan actualizar(LimiteDePlan limite);

    /** El plan y lo que ya se usa («12 de 40»), en UNA consulta. */
    ContadorDelPlan contador(UUID negocioId);
}
