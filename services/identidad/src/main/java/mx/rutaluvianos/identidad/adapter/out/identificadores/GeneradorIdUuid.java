package mx.rutaluvianos.identidad.adapter.out.identificadores;

import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Identificadores UUID generados por la aplicación, nunca por la base (docs/50 §5, docs/59 §1).
 */
@Component
public class GeneradorIdUuid implements GeneradorId {

    @Override
    public UsuarioId generar() {
        return UsuarioId.generar();
    }
}
