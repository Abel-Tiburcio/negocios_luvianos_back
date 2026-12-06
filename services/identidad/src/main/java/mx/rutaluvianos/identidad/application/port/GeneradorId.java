package mx.rutaluvianos.identidad.application.port;

import mx.rutaluvianos.identidad.domain.UsuarioId;

/**
 * Puerto de salida para crear identificadores (docs/50 seccion 5).
 * Lo implementa el adaptador de UUID: nunca los genera la base de datos.
 */
public interface GeneradorId {

    UsuarioId generar();
}
