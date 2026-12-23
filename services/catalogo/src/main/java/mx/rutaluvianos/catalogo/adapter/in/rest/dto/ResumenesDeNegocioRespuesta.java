package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** «Mis negocios»: una línea por negocio, sin teléfono ni domicilio. */
public record ResumenesDeNegocioRespuesta(List<Resumen> negocios) {

    public record Resumen(UUID id, String nombreComercial, String estado, String motivoRechazo, String motivoSuspension,
            long version, Instant creadoEn) {
    }
}
