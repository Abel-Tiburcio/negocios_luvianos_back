package mx.rutaluvianos.identidad.adapter.out.tiempo;

import java.time.Instant;

import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.Reloj;

/**
 * Reloj real del servicio (docs/50 §5).
 *
 * <p>El dominio y los casos de uso nunca leen la hora del sistema: reciben un {@link Instant}
 * de este puerto. Así las pruebas usan un reloj fijo y aquí queda el único lugar que consulta
 * la hora de verdad.</p>
 */
@Component
public class RelojDelSistema implements Reloj {

    @Override
    public Instant ahora() {
        return Instant.now();
    }
}
