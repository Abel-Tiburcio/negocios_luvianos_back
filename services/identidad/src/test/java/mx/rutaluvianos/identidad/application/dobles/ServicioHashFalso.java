package mx.rutaluvianos.identidad.application.dobles;

import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;

/**
 * Hash falso y reversible a proposito: {@code hash("123456")} siempre es {@code "hash:123456"}.
 * Permite comprobar que lo guardado es el hash y nunca el codigo en claro.
 */
public final class ServicioHashFalso implements ServicioHash {

    public static final String PREFIJO = "hash:";

    @Override
    public String hash(String texto) {
        return PREFIJO + texto;
    }

    @Override
    public boolean coincide(String texto, String hash) {
        return hash(texto).equals(hash);
    }
}
