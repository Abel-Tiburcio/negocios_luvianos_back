package mx.rutaluvianos.identidad.application.dobles;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.domain.valor.SesionId;

/**
 * Doble en memoria de {@link SesionesRevocadas} con el reloj de la prueba: permite mirar la lista y
 * avanzar el tiempo sin esperar a que venza un token.
 */
public final class SesionesRevocadasFalsas implements SesionesRevocadas {

    private final Map<SesionId, Instant> hasta = new LinkedHashMap<>();
    private final Reloj reloj;

    public SesionesRevocadasFalsas(Reloj reloj) {
        this.reloj = reloj;
    }

    @Override
    public void revocar(SesionId sesion, Instant momento) {
        hasta.merge(sesion, momento, (actual, nuevo) -> actual.isAfter(nuevo) ? actual : nuevo);
    }

    @Override
    public boolean estaRevocada(SesionId sesion) {
        Instant limite = hasta.get(sesion);
        return limite != null && reloj.ahora().isBefore(limite);
    }

    public int cuantas() {
        return hasta.size();
    }
}
