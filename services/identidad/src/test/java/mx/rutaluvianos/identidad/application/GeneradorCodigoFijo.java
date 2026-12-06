package mx.rutaluvianos.identidad.application;

import mx.rutaluvianos.identidad.application.port.GeneradorCodigo;

/** Generador de codigos predecible, para probar sin aleatoriedad. */
final class GeneradorCodigoFijo implements GeneradorCodigo {

    static final String CODIGO = "123456";

    private String codigo = CODIGO;

    @Override
    public String generar() {
        return codigo;
    }

    void cambiar(String nuevo) {
        codigo = nuevo;
    }
}
