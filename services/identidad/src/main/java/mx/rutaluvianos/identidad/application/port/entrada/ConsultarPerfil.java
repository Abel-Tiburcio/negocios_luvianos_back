package mx.rutaluvianos.identidad.application.port.entrada;

import mx.rutaluvianos.identidad.application.dto.Perfil;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Caso de uso de entrada CU-06: consultar el perfil de la persona de la sesion
 * (docs/59 seccion 3.7, decision 173).
 *
 * <p><strong>Nace como interfaz</strong> porque es un caso de uso nuevo del nucleo: la regla
 * «interfaces primero» exige declararlo en {@code application/port/} y que su implementacion
 * ({@code ServicioConsultarPerfil}) lo implemente. Los casos de uso que ya existian
 * ({@code IniciarSesion}, {@code CerrarSesion}) se quedan como estan (decision 172).</p>
 *
 * <p>El identificador lo deja el {@code FiltroDeToken} en la peticion despues de validar el
 * Bearer. Este caso de uso no ve el token: solo recibe de quien es la sesion.</p>
 */
public interface ConsultarPerfil {

    /**
     * Devuelve el perfil completo de esa persona.
     *
     * @throws mx.rutaluvianos.identidad.domain.error.SesionInvalida si la cuenta ya no existe
     */
    Perfil ejecutar(UsuarioId usuarioId);
}
