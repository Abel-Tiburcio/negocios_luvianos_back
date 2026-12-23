package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.util.UUID;

/** Un valor de atributo en una petición: el atributo y su texto. */
public record ValorDeAtributoRest(UUID atributoId, String valor) {
}
