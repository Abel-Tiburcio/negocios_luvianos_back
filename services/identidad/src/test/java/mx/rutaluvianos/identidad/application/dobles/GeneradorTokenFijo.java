package mx.rutaluvianos.identidad.application.dobles;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorToken;

/** Generador de tokens predecible: token-1, token-2, ... Asi la prueba sabe cual se entrego. */
public final class GeneradorTokenFijo implements GeneradorToken {

    private int secuencia;

    @Override
    public String generar() {
        secuencia++;
        return "token-" + secuencia;
    }
}
