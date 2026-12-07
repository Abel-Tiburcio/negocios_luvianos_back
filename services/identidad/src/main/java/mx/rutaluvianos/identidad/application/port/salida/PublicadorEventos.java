package mx.rutaluvianos.identidad.application.port.salida;

import java.util.List;

/**
 * Puerto de salida para publicar los eventos de dominio al outbox (docs/50 secciones 5 y 6).
 * Lo implementa el adaptador de eventos.
 */
public interface PublicadorEventos {

    void publicar(List<Object> eventos);
}
