package mx.rutaluvianos.identidad.application;

import mx.rutaluvianos.identidad.application.port.ServicioHash;

/**
 * Hash falso y reversible a proposito: {@code hash("123456")} siempre es {@code "hash:123456"}.
 * Permite comprobar que lo guardado es el hash y nunca el codigo en claro.
 */
final class ServicioHashFalso implements ServicioHash {

    static final String PREFIJO = "hash:";

    @Override
    public String hash(String texto) {
        return PREFIJO + texto;
    }

    @Override
    public boolean coincide(String texto, String hash) {
        return hash(texto).equals(hash);
    }
}
