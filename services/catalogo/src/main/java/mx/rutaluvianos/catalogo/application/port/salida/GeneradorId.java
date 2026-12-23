package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.UUID;

/** De dónde salen los identificadores nuevos. */
public interface GeneradorId {

    UUID nuevo();
}
