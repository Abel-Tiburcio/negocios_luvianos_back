package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Instant;
import java.util.List;

import mx.rutaluvianos.identidad.domain.modelo.CodigoDeRecuperacion;
import mx.rutaluvianos.identidad.domain.valor.CodigoDeRecuperacionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Puerto de salida de los códigos de recuperación (docs/52 §6). Solo guarda hashes. */
public interface RepositorioCodigosDeRecuperacion {

    /** Borra los códigos que tuviera la persona y deja exactamente estos (configurar de nuevo). */
    void reemplazarTodos(UsuarioId usuarioId, List<CodigoDeRecuperacion> nuevos);

    /** Los que todavía no se han gastado. */
    List<CodigoDeRecuperacion> sinGastar(UsuarioId usuarioId);

    /**
     * Gasta el código <strong>de forma atómica</strong>: devuelve {@code false} si otra petición ya lo
     * gastó (dos peticiones a la vez con el mismo código no pasan las dos, S13).
     */
    boolean gastar(CodigoDeRecuperacionId id, Instant ahora);
}
