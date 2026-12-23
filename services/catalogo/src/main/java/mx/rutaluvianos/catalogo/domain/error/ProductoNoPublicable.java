package mx.rutaluvianos.catalogo.domain.error;

import java.util.List;

/**
 * Al producto le falta algo para publicarse (400; docs/84 R3; docs/88 P6, P7 y P9). El mensaje dice qué falta: peso, medidas,
 * categoría, un atributo obligatorio (por su nombre) o un artículo con precio y stock.
 */
public class ProductoNoPublicable extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    private final List<String> faltantes;

    public ProductoNoPublicable(List<String> faltantes) {
        super("Para publicar el producto falta: %s".formatted(String.join(", ", faltantes)));
        this.faltantes = List.copyOf(faltantes);
    }

    public List<String> faltantes() {
        return faltantes;
    }
}
