package mx.rutaluvianos.identidad.application;

import java.util.ArrayList;
import java.util.List;

import mx.rutaluvianos.identidad.application.port.PublicadorEventos;

/** Doble del outbox: guarda los eventos publicados para poder examinarlos. */
final class PublicadorEventosFalso implements PublicadorEventos {

    private final List<Object> publicados = new ArrayList<>();

    @Override
    public void publicar(List<Object> eventos) {
        publicados.addAll(eventos);
    }

    List<Object> publicados() {
        return List.copyOf(publicados);
    }
}
