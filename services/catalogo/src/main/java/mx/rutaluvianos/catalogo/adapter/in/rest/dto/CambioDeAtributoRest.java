package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

/** Cuerpo de {@code PUT /v1/admin/categorias/{id}/atributos/{atributoId}} (v1). {@code version} es obligatoria. */
public record CambioDeAtributoRest(String nombre, Boolean obligatorio, Boolean visibleEnFiltro, Long version) {
}
