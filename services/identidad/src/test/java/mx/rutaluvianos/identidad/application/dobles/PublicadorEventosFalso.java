package mx.rutaluvianos.identidad.application.dobles;

import java.util.ArrayList;
import java.util.List;

import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;

/** Doble del outbox: guarda los eventos publicados para poder examinarlos. */
public final class PublicadorEventosFalso implements PublicadorEventos {

    private final List<Object> publicados = new ArrayList<>();

    @Override
    public void publicar(List<Object> eventos) {
        publicados.addAll(eventos);
    }

    public List<Object> publicados() {
        return List.copyOf(publicados);
    }
}
