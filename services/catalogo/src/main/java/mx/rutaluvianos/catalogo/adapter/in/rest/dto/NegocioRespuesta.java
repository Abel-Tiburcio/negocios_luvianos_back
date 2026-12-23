package mx.rutaluvianos.catalogo.adapter.in.rest.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.valor.TramoDeHorario;

/**
 * El negocio para quien tiene derecho a verlo completo: su dueña o el admin. {@code usuarioDuenoId} solo lo lleva la
 * versión del admin. Lo público es otro tipo ({@code FichaPublicaRespuesta}), sin teléfono ni nada interno.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NegocioRespuesta(
        UUID id,
        String nombreComercial,
        String descripcion,
        String logoUrl,
        String telefono,
        UUID categoriaPrincipalId,
        UUID municipioId,
        String estado,
        String motivoRechazo,
        String motivoSuspension,
        String direccion,
        BigDecimal lat,
        BigDecimal lng,
        UUID zonaId,
        List<Tramo> horario,
        long version,
        Instant creadoEn,
        Instant actualizadoEn,
        UUID usuarioDuenoId) {

    public record Tramo(String dia, String abre, String cierra) {
    }

    public static NegocioRespuesta de(Negocio n, boolean paraAdmin) {
        var s = n.sucursal();
        return new NegocioRespuesta(n.id(), n.nombre().texto(), n.descripcion(), n.logoUrl(),
                n.telefono() == null ? null : n.telefono().numero(), n.categoriaPrincipalId(), n.municipioId(),
                n.estado().name(), n.motivoRechazo(), n.motivoSuspension(),
                s == null || s.direccion() == null ? null : s.direccion().texto(),
                s == null || s.pin() == null ? null : s.pin().lat(),
                s == null || s.pin() == null ? null : s.pin().lng(),
                s == null ? null : s.zonaId(),
                s == null || s.horario() == null ? null : s.horario().tramos().stream().map(NegocioRespuesta::tramo).toList(),
                n.version(), n.creadoEn(), n.actualizadoEn(), paraAdmin ? n.usuarioDuenoId() : null);
    }

    private static Tramo tramo(TramoDeHorario t) {
        return new Tramo(t.dia().name(), t.abre().toString(), t.cierra().toString());
    }
}
