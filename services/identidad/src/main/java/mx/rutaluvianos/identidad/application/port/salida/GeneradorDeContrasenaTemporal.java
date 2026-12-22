package mx.rutaluvianos.identidad.application.port.salida;

/**
 * Puerto de salida: la contraseña temporal del primer admin (docs/83 A2). Lo implementa un adaptador
 * con {@code SecureRandom}; va como puerto para poder probar sin aleatoriedad y para que el nucleo
 * no dependa de como se genera.
 */
public interface GeneradorDeContrasenaTemporal {

    /** Una contraseña nueva, aleatoria y suficientemente larga para las reglas de {@code Contrasena}. */
    String generar();
}
