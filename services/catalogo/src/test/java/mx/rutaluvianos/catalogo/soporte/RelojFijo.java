package mx.rutaluvianos.catalogo.soporte;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import mx.rutaluvianos.catalogo.application.port.salida.Reloj;

/**
 * Un reloj que solo se mueve cuando la prueba lo manda: reemplaza a los {@code Thread.sleep}, que son lentos y
 * frágiles. Sirve como {@link Reloj} del núcleo y, con {@link #comoClock()}, como {@link Clock} de Java.
 */
public final class RelojFijo implements Reloj {

    private volatile Instant ahora;

    public RelojFijo(Instant inicio) {
        this.ahora = inicio;
    }

    @Override
    public Instant ahora() {
        return ahora;
    }

    public void avanzar(Duration tiempo) {
        ahora = ahora.plus(tiempo);
    }

    public Clock comoClock() {
        return new Clock() {
            @Override
            public java.time.ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zona) {
                return this;
            }

            @Override
            public Instant instant() {
                return ahora;
            }
        };
    }
}
