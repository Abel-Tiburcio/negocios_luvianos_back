package mx.rutaluvianos.catalogo.application.dto;

import java.time.Instant;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;

/** Una línea de «mis negocios»: lo justo para elegir uno y saber en qué va (con el motivo si lo rechazaron o suspendieron). */
public record ResumenDeNegocio(UUID id, String nombreComercial, EstadoDeNegocio estado, String motivoRechazo,
        String motivoSuspension, long version, Instant creadoEn) {
}
