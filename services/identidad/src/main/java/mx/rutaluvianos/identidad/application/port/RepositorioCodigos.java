package mx.rutaluvianos.identidad.application.port;

import java.time.Instant;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.TipoCodigo;
import mx.rutaluvianos.identidad.domain.UsuarioId;

/**
 * Puerto de salida para guardar y buscar los codigos de 6 digitos (docs/54 seccion 6.6).
 * Lo implementa {@code adapter/out/persistencia} con la tabla {@code codigo_acceso}
 * (docs/39 seccion 4.2); el dominio no sabe que existe SQL.
 */
public interface RepositorioCodigos {

    /** El codigo <strong>no usado</strong> mas reciente de ese usuario y tipo. */
    Optional<CodigoAcceso> buscarVigente(UsuarioId usuarioId, TipoCodigo tipo);

    void guardar(CodigoAcceso codigo);

    /** Al pedir uno nuevo, los anteriores dejan de servir: si no, habria varios validos a la vez. */
    void invalidarAnteriores(UsuarioId usuarioId, TipoCodigo tipo, Instant ahora);
}
