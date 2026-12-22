package mx.rutaluvianos.identidad.application.port.salida;

/**
 * Puerto de salida para cifrar en reposo el secreto TOTP (docs/83 S6).
 *
 * <p>El {@code contexto} (el id del usuario) queda atado al cifrado: un secreto copiado a la fila de
 * otra persona no descifra. La clave nunca pasa por este puerto: la tiene el adaptador, que la lee de
 * la configuración (variable de entorno) y no arranca sin ella.</p>
 */
public interface CifradorDeSecretos {

    /** @return texto listo para guardar; nunca contiene el secreto en claro */
    String cifrar(byte[] secretoEnClaro, String contexto);

    /** @throws IllegalStateException si el texto fue alterado, es de otro contexto o la clave no es la misma */
    byte[] descifrar(String cifrado, String contexto);
}
