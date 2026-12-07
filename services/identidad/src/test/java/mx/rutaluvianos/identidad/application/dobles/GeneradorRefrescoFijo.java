package mx.rutaluvianos.identidad.application.dobles;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeRefresco;

/** Generador de refrescos predecible: refresco-1, refresco-2, ... Así la prueba sabe cuál se entregó. */
public final class GeneradorRefrescoFijo implements GeneradorDeRefresco {

    private int secuencia;

    @Override
    public String generar() {
        secuencia++;
        return "refresco-%d".formatted(secuencia);
    }
}
