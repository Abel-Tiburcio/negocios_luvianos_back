package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Cuerpo de {@code POST /v1/negocios} y {@code PUT /v1/negocios/{id}}. Solo lo que la persona dueña puede decir:
 * <strong>no hay campo de estado, dueño, motivos, logo, versión interna ni identificador</strong>; si llegan en el JSON se
 * ignoran (docs/87 N28). {@code version} es la que la persona vio al leer (opcional). {@code null} = no lo cambies.
 */
public record SolicitudDeNegocioRest(
        String nombreComercial,
        String descripcion,
        String telefono,
        UUID categoriaPrincipalId,
        UUID municipioId,
        String direccion,
        BigDecimal lat,
        BigDecimal lng,
        UUID zonaId,
        List<Tramo> horario,
        Long version) {

    /** Un tramo del horario: día en mayúsculas ({@code LUNES}), hora de apertura y de cierre {@code HH:mm}. */
    public record Tramo(String dia, String abre, String cierra) {
    }
}
