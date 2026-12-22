package mx.rutaluvianos.identidad.application.port.salida;

/**
 * Puerto de salida que fabrica el valor secreto del enlace de invitación: aleatorio, impredecible y de
 * al menos 32 bytes de entropía (I10). Lo implementa un adaptador con {@code SecureRandom}.
 */
public interface GeneradorDeTokenDeInvitacion {

    /** Un valor nuevo cada vez; en base64url, sin relleno. */
    String generar();
}
