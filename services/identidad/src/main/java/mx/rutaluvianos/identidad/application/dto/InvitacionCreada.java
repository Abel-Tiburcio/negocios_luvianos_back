package mx.rutaluvianos.identidad.application.dto;

import java.time.Instant;
import java.util.UUID;

import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.valor.InvitacionId;

/**
 * Lo que se responde al invitar. Es <strong>idéntico</strong> exista o no una cuenta con ese correo (I9):
 * no hay ni un campo que dependa de eso. Nunca lleva el valor del enlace (I15), solo su identificador.
 *
 * @param correoEnmascarado lo que el invitador escribió, tapado a la mitad (no es dato nuevo para él)
 */
public record InvitacionCreada(InvitacionId id,
                               Rol rol,
                               UUID negocioId,
                               String correoEnmascarado,
                               Instant venceEn) {
}
