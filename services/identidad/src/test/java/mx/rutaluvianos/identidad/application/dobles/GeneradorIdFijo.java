package mx.rutaluvianos.identidad.application.dobles;

import java.util.Locale;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Generador de ids predecible: 00000000-0000-0000-0000-000000000001, ... */
public final class GeneradorIdFijo implements GeneradorId {

    private int secuencia;

    @Override
    public UsuarioId generar() {
        secuencia++;
        return UsuarioId.de(String.format(Locale.ROOT, "00000000-0000-0000-0000-%012d", secuencia));
    }
}
