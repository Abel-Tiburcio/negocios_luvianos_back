package mx.rutaluvianos.catalogo.application.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.valor.CambiosDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.TramoDeHorario;

/**
 * Los datos que la persona dueña manda al crear o editar su negocio, tal como llegaron (sin validar). Todo es opcional
 * al editar ({@code null} = no lo cambies); al crear, el nombre es obligatorio. <strong>No hay estado, dueño, motivo ni
 * identificador</strong> (docs/87 N28): lo que no está aquí, una petición no lo puede fijar.
 */
public record DatosDeNegocio(
        String nombreComercial,
        String descripcion,
        String telefono,
        UUID categoriaPrincipalId,
        UUID municipioId,
        String direccion,
        BigDecimal lat,
        BigDecimal lng,
        UUID zonaId,
        List<TramoSolicitado> horario) {

    /** Valida todo con las reglas del dominio; cualquier dato malo es un 400. */
    public CambiosDeNegocio aCambios() {
        List<TramoDeHorario> tramos = horario == null ? null : horario.stream()
                .map(t -> t == null ? TramoDeHorario.de(null, null, null) : TramoDeHorario.de(t.dia(), t.abre(), t.cierra()))
                .toList();
        return CambiosDeNegocio.de(nombreComercial, descripcion, telefono, categoriaPrincipalId, municipioId, direccion,
                lat, lng, zonaId, tramos);
    }
}
