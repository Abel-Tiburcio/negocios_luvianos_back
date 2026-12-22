package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Lo que devuelve el comando: la cuenta creada y la contraseña temporal <strong>en claro</strong>,
 * que existe solo aqui y se muestra una vez (docs/83 A2).
 *
 * <p>Ni {@code toString()} la imprime: un log o un mensaje de error que mencionara este objeto no
 * puede filtrarla.</p>
 */
public record PrimerAdminCreado(UsuarioId id, Correo correo, String contrasenaTemporal) {

    @Override
    public String toString() {
        return "PrimerAdminCreado[id=%s, correo=%s, contrasenaTemporal=oculta]"
                .formatted(id, Enmascarador.correo(correo == null ? null : correo.valor()));
    }
}
