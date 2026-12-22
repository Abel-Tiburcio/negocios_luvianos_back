package mx.rutaluvianos.catalogo.application.port.salida;

import java.time.Instant;

/** De dónde sale «ahora»: nunca del reloj de la base, para poder probar con tiempo fijo. */
public interface Reloj {

    Instant ahora();
}
