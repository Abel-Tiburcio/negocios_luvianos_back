package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Instant;
import java.util.UUID;

import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.valor.Correo;

/**
 * Puerto de salida para mandar por correo el enlace de una invitación (decisión 218).
 *
 * <p>Es <strong>el único sitio donde el valor del enlace sale del servicio</strong>: viaja en el correo y
 * en ningún otro lado (ni respuesta, ni registro, ni auditoría). Se llama <em>después</em> de confirmar
 * la transacción: un correo no se deshace. Como {@link EnviadorCodigo}, todavía no tiene proveedor real.</p>
 */
public interface EnviadorDeInvitaciones {

    /**
     * @param destino   a quién se invita
     * @param token     el valor secreto del enlace; el adaptador lo arma dentro del correo y no lo registra
     * @param rol       qué rol se ofrece
     * @param negocioId de qué negocio ({@code null} = plataforma)
     * @param venceEn   hasta cuándo sirve el enlace
     */
    void enviarPorCorreo(Correo destino, String token, Rol rol, UUID negocioId, Instant venceEn);
}
