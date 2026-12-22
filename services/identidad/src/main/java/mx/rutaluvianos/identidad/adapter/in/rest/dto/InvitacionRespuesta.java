package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import java.time.Instant;

import mx.rutaluvianos.identidad.application.dto.InvitacionCreada;

/**
 * Respuesta de invitar (API 1.8.0). Es la <strong>misma</strong> exista o no una cuenta con ese correo
 * (docs/83 I9) y <strong>nunca</strong> trae el valor del enlace (I15): solo el identificador, con el
 * que se anula, y hasta cuándo sirve.
 */
public record InvitacionRespuesta(String id,
                                  String rol,
                                  String negocioId,
                                  String correo,
                                  String estado,
                                  Instant venceEn) {

    public static InvitacionRespuesta de(InvitacionCreada creada) {
        return new InvitacionRespuesta(
                creada.id().valor().toString(),
                creada.rol().codigo(),
                creada.negocioId() == null ? null : creada.negocioId().toString(),
                creada.correoEnmascarado(),
                "PENDIENTE",
                creada.venceEn());
    }
}
