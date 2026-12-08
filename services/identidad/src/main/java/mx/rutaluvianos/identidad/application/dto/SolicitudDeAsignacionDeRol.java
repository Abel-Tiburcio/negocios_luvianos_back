package mx.rutaluvianos.identidad.application.dto;

import java.util.UUID;

import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Lo que pide {@code AsignarRol}: quién lo pide, a quién, qué rol y en qué negocio (docs/69 §7).
 *
 * <p>{@code correo} y {@code rol} llegan como texto porque vienen de un JSON; el caso de uso los
 * convierte con los objetos del dominio ({@code Correo}, {@code Rol.deCodigo}) y así un correo
 * malformado o un rol inventado se rechazan con el error de negocio que ya existe, no con un
 * {@code valueOf} en inglés.</p>
 *
 * <p>{@code solicitante} no viene del cuerpo: lo pone el controlador desde el claim {@code sub} del
 * token ya autenticado. El cuerpo nunca decide quién pide.</p>
 */
public record SolicitudDeAsignacionDeRol(UsuarioId solicitante,
                                         String correo,
                                         String rol,
                                         UUID negocioId) {
}
