package mx.rutaluvianos.identidad.application.dobles;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeTokenDeInvitacion;

/** Enlaces predecibles y distintos: {@code enlace-secreto-1}, {@code enlace-secreto-2}, ... */
public final class GeneradorDeTokenDeInvitacionFijo implements GeneradorDeTokenDeInvitacion {

    private int secuencia;

    @Override
    public String generar() {
        secuencia++;
        return "enlace-secreto-%d-con-relleno-para-que-sea-largo".formatted(secuencia);
    }
}
