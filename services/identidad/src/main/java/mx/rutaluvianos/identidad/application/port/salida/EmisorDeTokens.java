package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Instant;
import java.util.List;

import mx.rutaluvianos.identidad.application.dto.TokenDeAcceso;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.estado.ViaDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Puerto de salida para emitir el <strong>token de acceso</strong> de una sesión (docs/70 §3.1).
 *
 * <p>Sustituye al antiguo {@code GeneradorToken}, que devolvía una cadena opaca: desde la decisión
 * 192 el acceso es un <strong>JWT firmado</strong> y el núcleo no puede firmarlo (firmar es
 * infraestructura). El caso de uso pide el token y recibe también su vencimiento, que es lo que la
 * API devuelve en {@code expiraEn}.</p>
 *
 * <p>Los datos personales <strong>no</strong> viajan aquí: el puerto recibe solo identificadores
 * ({@code usuarioId}, {@code sesionId}), el estado de la cuenta y sus <strong>roles vigentes</strong>,
 * que es exactamente lo que llevan los claims {@code sub}, {@code sid}, {@code est} y {@code rol}. Ni
 * correo, ni teléfono, ni nombre (docs/70 §3.1).</p>
 *
 * <p><strong>Los roles se pasan como asignaciones del dominio, no como cadenas</strong> (docs/69 §8,
 * {@code elTokenLlevaLosRoles}): el caso de uso no decide cómo se escribe el claim —el adaptador arma
 * {@code dueno:<negocioId>}— y el núcleo no se llena de formato de token.</p>
 *
 * <p>Lo implementa {@code adapter/out/seguridad} con {@code JwtEncoder} y HS256. Este puerto no
 * expone ningún tipo de Spring: el núcleo sigue siendo Java puro (regla 5 de la arquitectura).</p>
 */
public interface EmisorDeTokens {

    /**
     * Emite el JWT de acceso para esa sesión.
     *
     * @param sesionId      sesión a la que pertenece (claim {@code sid}: permite revocar por sesión)
     * @param usuarioId     de quién es (claim {@code sub})
     * @param estado        estado de la cuenta en este momento (claim {@code est})
     * @param rolesVigentes lo que la persona puede ejercer ahora (claim {@code rol}); vacío si no tiene
     * @param emitidoEn     instante de emisión (claim {@code iat}); el {@code exp} lo calcula el adaptador
     * @return el valor firmado y su vencimiento
     */
    TokenDeAcceso emitir(SesionId sesionId, UsuarioId usuarioId, EstadoUsuario estado,
            List<AsignacionDeRol> rolesVigentes, Instant emitidoEn);

    /**
     * Igual que {@link #emitir}, pero el acceso lleva la marca {@code amr} de que la sesión <strong>pasó el
     * segundo paso</strong> y con qué (docs/83 S21). Solo se llama para sesiones que de verdad lo pasaron:
     * al completar el segundo paso y al refrescar una sesión que ya lo tenía.
     */
    TokenDeAcceso emitirConSegundoPaso(SesionId sesionId, UsuarioId usuarioId, EstadoUsuario estado,
            List<AsignacionDeRol> rolesVigentes, Instant emitidoEn, ViaDelSegundoPaso via);

    /**
     * El <strong>acceso intermedio</strong>: un token de un solo propósito que solo sirve para completar o
     * configurar el segundo paso (docs/83 S1, S3, S4). No lleva {@code sid} ni roles, no corresponde a
     * ninguna sesión y ninguna ruta de la API lo acepta salvo las del segundo paso.
     *
     * @param recordarme  lo que pidió la persona al entrar; se conserva para la sesión que se abrirá
     * @param dispositivo idem
     */
    TokenDeAcceso emitirIntermedio(UsuarioId usuarioId, boolean recordarme, String dispositivo,
            Instant emitidoEn);

    /**
     * El <strong>acceso intermedio del cambio de contraseña</strong> (decisión 270, docs/85 T1 a T4):
     * nace de la contraseña temporal correcta y solo sirve para {@code POST /v1/sesiones/cambio-contrasena}.
     * Lleva {@code prp=cambio-contrasena}, un {@code jti} propio y ni {@code sid} ni roles; es de un solo
     * uso. El intermedio del segundo paso no sirve aquí ni este sirve allá.
     */
    TokenDeAcceso emitirIntermedioDeCambioDeContrasena(UsuarioId usuarioId, Instant emitidoEn);
}
