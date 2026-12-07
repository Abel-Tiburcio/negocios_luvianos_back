package mx.rutaluvianos.identidad.application.dobles;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorCodigo;

/** Generador de codigos predecible, para probar sin aleatoriedad. */
public final class GeneradorCodigoFijo implements GeneradorCodigo {

    public static final String CODIGO = "123456";

    @Override
    public String generar() {
        return CODIGO;
    }
}
