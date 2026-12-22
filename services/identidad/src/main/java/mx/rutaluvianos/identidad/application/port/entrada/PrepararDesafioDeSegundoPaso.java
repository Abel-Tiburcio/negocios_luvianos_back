package mx.rutaluvianos.identidad.application.port.entrada;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.DesafioDeSegundoPaso;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;

/**
 * Decide si quien acaba de poner bien su contraseña necesita el segundo paso (docs/83 S1 y S2) y, si lo
 * necesita, le prepara el desafío: el acceso intermedio y, si su método es el correo, el código.
 *
 * <p>Lo llama {@code IniciarSesion} después de comprobar la contraseña y el estado de la cuenta.</p>
 */
public interface PrepararDesafioDeSegundoPaso {

    /**
     * @return el desafío, o vacío si esta persona entra sin segundo paso (no tiene roles que lo exijan
     *         o el segundo paso está deshabilitado en este despliegue)
     * @throws mx.rutaluvianos.identidad.domain.error.SegundoPasoBloqueado si está bloqueado por intentos
     */
    Optional<DesafioDeSegundoPaso> preparar(Usuario usuario, List<AsignacionDeRol> rolesVigentes,
            boolean recordarme, String dispositivo, String ip, Instant ahora);
}
