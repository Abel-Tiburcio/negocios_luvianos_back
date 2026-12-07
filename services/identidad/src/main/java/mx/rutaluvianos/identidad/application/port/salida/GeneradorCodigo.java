package mx.rutaluvianos.identidad.application.port.salida;

/**
 * Puerto de salida para crear el codigo de 6 digitos que se le manda a la persona
 * (docs/54 seccion 6.6 bis). Lo implementa un adaptador con {@code SecureRandom}.
 *
 * <p>Va como puerto y no dentro del dominio para poder probar con un codigo fijo ("123456")
 * sin aleatoriedad.</p>
 */
public interface GeneradorCodigo {

    /** Devuelve un codigo de 6 digitos, ya listo para enviarse. */
    String generar();
}
