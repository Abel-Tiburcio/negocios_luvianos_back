package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Instant;

/**
 * Puerto de salida para obtener "ahora" (docs/50 seccion 5): el agregado nunca lee el reloj
 * del sistema, la aplicacion le pasa la fecha. Asi se prueba sin esperar.
 */
public interface Reloj {

    Instant ahora();
}
