package mx.rutaluvianos.identidad.application.port.salida;

/**
 * Puerto de salida para crear el token de una sesion (docs/55 seccion 4).
 *
 * <p>Lo implementa un adaptador con {@code SecureRandom}: 32 bytes aleatorios en base64url. El
 * token en claro solo se muestra una vez; lo que se guarda es su hash (docs/55 seccion 7).</p>
 */
public interface GeneradorToken {

    String generar();
}
