package mx.rutaluvianos.identidad.adapter.out.eventos;

import java.util.List;

import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;

/**
 * Publicador pendiente del outbox (decisión 145).
 *
 * <p>Todavía no existe la tabla de outbox ni el publicador real. Este adaptador <strong>no
 * publica nada</strong> y, a propósito, tampoco registra los eventos: llevan correo y teléfono
 * (decisión 145) y escribir su {@code toString()} en el registro filtraría datos personales.
 * Cuando se construya el outbox, este bean se sustituye y los casos de uso no cambian.</p>
 */
@Component
public class PublicadorEventosPendienteDeOutbox implements PublicadorEventos {

    @Override
    public void publicar(List<Object> eventos) {
        // Sin outbox todavía (decisión 145): nada que publicar y nada que registrar.
    }
}
