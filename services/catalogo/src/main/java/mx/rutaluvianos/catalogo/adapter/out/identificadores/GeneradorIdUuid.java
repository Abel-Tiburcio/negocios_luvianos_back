package mx.rutaluvianos.catalogo.adapter.out.identificadores;

import java.util.UUID;

import org.springframework.stereotype.Component;

import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;

/** Identificadores UUID aleatorios (v4). */
@Component
public class GeneradorIdUuid implements GeneradorId {

    @Override
    public UUID nuevo() {
        return UUID.randomUUID();
    }
}
