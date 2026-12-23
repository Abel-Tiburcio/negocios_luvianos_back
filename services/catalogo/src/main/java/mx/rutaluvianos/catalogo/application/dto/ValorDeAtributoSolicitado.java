package mx.rutaluvianos.catalogo.application.dto;

import java.util.UUID;

/** Un valor de atributo tal como llegó en la petición (sin validar): el atributo y su texto. */
public record ValorDeAtributoSolicitado(UUID atributoId, String valor) {
}
