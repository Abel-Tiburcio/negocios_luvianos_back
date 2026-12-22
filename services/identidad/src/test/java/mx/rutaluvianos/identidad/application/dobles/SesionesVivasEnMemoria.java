package mx.rutaluvianos.identidad.application.dobles;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import mx.rutaluvianos.identidad.application.port.salida.SesionesVivas;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Doble de {@link SesionesVivas}: las sesiones vivas que la prueba siembra. */
public final class SesionesVivasEnMemoria implements SesionesVivas {

    private final Map<UsuarioId, List<SesionId>> vivas = new LinkedHashMap<>();

    public void sembrar(UsuarioId usuarioId, SesionId... sesiones) {
        vivas.put(usuarioId, List.of(sesiones));
    }

    @Override
    public List<SesionId> vivasDe(UsuarioId usuarioId, Instant ahora) {
        return vivas.getOrDefault(usuarioId, List.of());
    }
}
