package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

/**
 * Cuerpo de {@code POST /v1/negocios/{id}/productos} (v1). El negocio sale SOLO de la ruta, nunca del
 * cuerpo: un {@code negocioId} que llegara aquí se ignora.
 */
public record SolicitudDeProductoRest(String nombre, String descripcion) {
}
