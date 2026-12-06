package mx.rutaluvianos.identidad.application;

import mx.rutaluvianos.identidad.application.port.GeneradorCodigo;

/** Generador de codigos predecible, para probar sin aleatoriedad. */
final class GeneradorCodigoFijo implements GeneradorCodigo {

    static final String CODIGO = "123456";

    @Override
    public String generar() {
        return CODIGO;
    }
}
