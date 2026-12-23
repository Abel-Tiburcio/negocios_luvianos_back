package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.util.List;

/** Lista de negocios (del admin): un objeto con la lista dentro, para poder agregar campos sin romper a nadie. */
public record NegociosRespuesta(List<NegocioRespuesta> negocios) {
}
