package mx.rutaluvianos.catalogo.domain.modelo;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Los límites del plan de UN negocio (docs/84 §3 y R5; docs/36 §4; decisiones 236 y 265). Un límite {@code null} es «sin
 * límite» (el plan Ultra); un {@code 0} impide crear. <strong>Ningún valor está en el código</strong>: los fija el administrador.
 * Mientras {@code pagos} no exista, esta copia local es la verdad.
 *
 * @param version la que se leyó; la sube el almacenamiento al guardar un cambio
 */
public record LimiteDePlan(UUID negocioId, Integer maxProductos, Integer maxUnidades, Integer maxFotos, Integer maxZonas,
        long version, Instant creadoEn, Instant actualizadoEn) {

    public LimiteDePlan {
        Objects.requireNonNull(negocioId, "El limite necesita negocio");
        Objects.requireNonNull(creadoEn, "El limite necesita fecha de creacion");
        Objects.requireNonNull(actualizadoEn, "El limite necesita fecha de cambio");
        for (Integer valor : new Integer[] {maxProductos, maxUnidades, maxFotos, maxZonas}) {
            if (valor != null && valor < 0) {
                throw new IllegalArgumentException("Un limite del plan no puede ser negativo");
            }
        }
    }

    public static LimiteDePlan nuevo(UUID negocioId, Integer maxProductos, Integer maxUnidades, Integer maxFotos,
            Integer maxZonas, Instant ahora) {
        return new LimiteDePlan(negocioId, maxProductos, maxUnidades, maxFotos, maxZonas, 0L, ahora, ahora);
    }

    /** Los mismos límites con otros valores (los que no se mandan quedan en «sin límite»: es un reemplazo completo). */
    public LimiteDePlan con(Integer nuevosProductos, Integer nuevasUnidades, Integer nuevasFotos, Integer nuevasZonas,
            Instant ahora) {
        return new LimiteDePlan(negocioId, nuevosProductos, nuevasUnidades, nuevasFotos, nuevasZonas, version, creadoEn, ahora);
    }
}
