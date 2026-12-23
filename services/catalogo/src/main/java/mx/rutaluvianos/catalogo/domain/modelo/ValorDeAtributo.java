package mx.rutaluvianos.catalogo.domain.modelo;

import java.util.Objects;
import java.util.UUID;

/** El valor que un producto o un artículo le da a un atributo de su categoría (docs/05 §4 ter): «Marca» = «Coca-Cola». */
public record ValorDeAtributo(UUID id, UUID atributoId, String valor) {

    public ValorDeAtributo {
        Objects.requireNonNull(id, "El valor necesita identificador");
        Objects.requireNonNull(atributoId, "El valor necesita atributo");
        Objects.requireNonNull(valor, "El valor no puede ser nulo");
    }
}
