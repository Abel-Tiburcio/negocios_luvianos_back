package mx.rutaluvianos.catalogo.application.dto;

import java.util.UUID;

/**
 * Lo que el público ve de un negocio aprobado (docs/84 §5.1; docs/87 N21). <strong>No tiene</strong> teléfono, dueño,
 * motivos, estado, versión ni fechas internas: lo que no está en este tipo no puede salir en la respuesta. Tampoco lleva
 * el domicilio ni el horario: la ficha completa se decide con el documento de pantallas del cliente.
 */
public record FichaPublicaDeNegocio(UUID id, String nombreComercial, String descripcion, String logoUrl,
        UUID categoriaId, String categoriaNombre, UUID municipioId) {

    /** La misma ficha con el nombre de la categoría ya resuelto. */
    public FichaPublicaDeNegocio conCategoria(String nombre) {
        return new FichaPublicaDeNegocio(id, nombreComercial, descripcion, logoUrl, categoriaId, nombre, municipioId);
    }
}
