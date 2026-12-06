package mx.rutaluvianos.identidad.application;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.port.Reloj;

/** Reloj que la prueba controla: nadie espera 24 horas para ver un codigo vencido. */
final class RelojFijo implements Reloj {

    private Instant ahora;

    RelojFijo(Instant ahora) {
        this.ahora = Objects.requireNonNull(ahora, "La fecha inicial es obligatoria");
    }

    @Override
    public Instant ahora() {
        return ahora;
    }

    void avanzar(Duration cuanto) {
        ahora = ahora.plus(cuanto);
    }
}
