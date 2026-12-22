package mx.rutaluvianos.catalogo.adapter.out.tiempo;

import java.time.Instant;

import org.springframework.stereotype.Component;

import mx.rutaluvianos.catalogo.application.port.salida.Reloj;

/** Reloj real del servidor (UTC). */
@Component
public class RelojDelSistema implements Reloj {

    @Override
    public Instant ahora() {
        return Instant.now();
    }
}
