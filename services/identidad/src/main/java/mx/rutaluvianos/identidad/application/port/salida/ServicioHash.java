package mx.rutaluvianos.identidad.application.port.salida;

/**
 * Puerto de salida para cifrar y comparar contrasenas (docs/50 seccion 5).
 * Lo implementa un adaptador con Argon2id; el dominio solo guarda el hash.
 */
public interface ServicioHash {

    String hash(String contrasena);

    boolean coincide(String contrasena, String hash);
}
