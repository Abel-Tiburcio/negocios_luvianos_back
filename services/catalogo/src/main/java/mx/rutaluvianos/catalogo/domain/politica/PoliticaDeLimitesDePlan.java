package mx.rutaluvianos.catalogo.domain.politica;

import mx.rutaluvianos.catalogo.domain.error.LimiteDePlanExcedido;
import mx.rutaluvianos.catalogo.domain.error.PlanNoConfigurado;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;

/**
 * Cuántos productos y cuántas unidades en stock deja el plan (docs/84 R5, C11; docs/88 P10, P11, P12, P13). Los valores salen
 * del plan que fijó el administrador: aquí no hay ningún número.
 *
 * <ul>
 *   <li>Sin plan ({@code null}) no se crea nada: no se inventa un plan ({@link PlanNoConfigurado}).</li>
 *   <li>Un límite {@code null} es «sin límite»; un {@code 0} impide crear.</li>
 *   <li><strong>El borde es exacto:</strong> con un límite de 10 y 9 productos se puede crear el décimo; el 11.º ya no. Con 48
 *       unidades de 50, agregar 2 cabe y agregar 3 no.</li>
 *   <li>Bajar el stock nunca se rechaza por el límite (aunque el plan se haya reducido por debajo de lo que ya hay).</li>
 * </ul>
 */
public final class PoliticaDeLimitesDePlan {

    private PoliticaDeLimitesDePlan() {
    }

    /** El plan del negocio, o {@link PlanNoConfigurado} si el admin todavía no lo cargó. */
    public static LimiteDePlan exigirPlan(LimiteDePlan plan) {
        if (plan == null) {
            throw new PlanNoConfigurado();
        }
        return plan;
    }

    /** Cabe un producto más si {@code productosActuales + 1} no pasa del límite. */
    public static void exigirQueCabeUnProducto(LimiteDePlan plan, long productosActuales) {
        Integer limite = exigirPlan(plan).maxProductos();
        if (limite != null && productosActuales + 1 > limite) {
            throw LimiteDePlanExcedido.deProductos(limite);
        }
    }

    /**
     * Caben {@code unidadesQueSeAgregan} más si el total no pasa del límite. Si no se agrega nada (o se quita), nunca se rechaza.
     */
    public static void exigirQueCabenUnidades(LimiteDePlan plan, long unidadesActuales, long unidadesQueSeAgregan) {
        Integer limite = exigirPlan(plan).maxUnidades();
        if (limite != null && unidadesQueSeAgregan > 0 && unidadesActuales + unidadesQueSeAgregan > limite) {
            throw LimiteDePlanExcedido.deUnidades(limite, unidadesActuales);
        }
    }
}
