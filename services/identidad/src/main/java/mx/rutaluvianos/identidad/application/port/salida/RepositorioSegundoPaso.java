package mx.rutaluvianos.identidad.application.port.salida;

import java.util.Optional;

import mx.rutaluvianos.identidad.domain.modelo.SegundoPaso;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Puerto de salida del segundo paso de cada persona (docs/83 §3). Una fila por usuario.
 *
 * <p>La tabla no lleva {@code negocio_id} ni RLS: el segundo paso es solo del personal de
 * plataforma, que no pertenece a ningún negocio (docs/43 §1).</p>
 */
public interface RepositorioSegundoPaso {

    Optional<SegundoPaso> buscarDe(UsuarioId usuarioId);

    /**
     * Inserta o actualiza el segundo paso de esa persona. Si otra petición lo cambió mientras tanto
     * lanza {@code ConcurrenciaEnConflicto}: así dos intentos a la vez con el mismo código no pasan
     * los dos (S9) ni se saltan la cuenta de fallos (S11).
     */
    void guardar(SegundoPaso segundoPaso);
}
