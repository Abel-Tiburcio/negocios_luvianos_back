package mx.rutaluvianos.catalogo.domain.politica;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.estado.NivelDeAtributo;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.ValorDeAtributo;
import mx.rutaluvianos.catalogo.domain.valor.TextoDeCatalogo;

/**
 * Qué valores de atributo acepta un producto o un artículo (docs/05 §4 ter): solo los de atributos de SU categoría (o de la
 * de su padre) y del nivel que toca (producto o artículo), una sola vez cada uno y con un texto válido (400). Los errores no
 * repiten lo recibido.
 */
public final class PoliticaDeValoresDeAtributo {

    public static final int LARGO_MAXIMO_VALOR = 200;

    private PoliticaDeValoresDeAtributo() {
    }

    /**
     * @param pedidos   atributo -> valor tal como llegó (crudo)
     * @param aplicables los atributos de la categoría del producto, de cualquier nivel
     * @param nivel     el nivel al que pertenece lo que se está guardando
     */
    public static List<ValorDeAtributo> validar(List<Map.Entry<UUID, String>> pedidos, List<AtributoDeCategoria> aplicables,
            NivelDeAtributo nivel, Supplier<UUID> ids) {
        Set<UUID> vistos = new HashSet<>();
        List<ValorDeAtributo> valores = new ArrayList<>();
        for (Map.Entry<UUID, String> pedido : pedidos) {
            UUID atributoId = pedido.getKey();
            boolean aplica = atributoId != null && aplicables.stream()
                    .anyMatch(a -> a.id().equals(atributoId) && a.nivel() == nivel);
            if (!aplica) {
                throw new SolicitudDeCatalogoInvalida(
                        "Un atributo no corresponde a la categoría ni al nivel (%s) de lo que se está guardando"
                                .formatted(nivel == NivelDeAtributo.PRODUCTO ? "producto" : "artículo"));
            }
            if (!vistos.add(atributoId)) {
                throw new SolicitudDeCatalogoInvalida("Un atributo viene repetido");
            }
            valores.add(new ValorDeAtributo(ids.get(), atributoId,
                    TextoDeCatalogo.corto(pedido.getValue(), LARGO_MAXIMO_VALOR, "El valor del atributo")));
        }
        return valores;
    }
}
