package mx.rutaluvianos.catalogo.domain.valor;

import java.util.Objects;
import java.util.UUID;

/** Un filtro {@code atr=<atributoId>:<valor>} de la búsqueda: igualdad del valor del atributo (sin rangos en el MVP, docs/93 §3). */
public record FiltroDeAtributo(UUID atributoId, String valor) {

    public FiltroDeAtributo {
        Objects.requireNonNull(atributoId, "El atributo es obligatorio");
        Objects.requireNonNull(valor, "El valor es obligatorio");
    }
}
