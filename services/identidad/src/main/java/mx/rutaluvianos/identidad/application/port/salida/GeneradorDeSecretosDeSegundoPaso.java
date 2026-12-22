package mx.rutaluvianos.identidad.application.port.salida;

/**
 * Puerto de salida para crear los secretos aleatorios del segundo paso (con {@code SecureRandom}).
 * Va como puerto para poder probar con valores fijos.
 */
public interface GeneradorDeSecretosDeSegundoPaso {

    /** 20 bytes aleatorios (160 bits, el tamaño que recomienda RFC 4226) para la app autenticadora. */
    byte[] nuevoSecretoDeApp();

    /** Un código de recuperación legible, por ejemplo {@code K7QXM-2PNVA}; con guion y en mayúsculas. */
    String nuevoCodigoDeRecuperacion();
}
