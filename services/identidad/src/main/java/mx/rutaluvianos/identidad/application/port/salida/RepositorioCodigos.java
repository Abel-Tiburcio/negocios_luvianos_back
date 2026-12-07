package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Instant;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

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

    /**
     * Cuantos codigos de ese usuario y tipo se crearon a partir de {@code desde}, contando tambien
     * los ya usados o invalidados. Es la cuenta que necesita la politica {@code LimiteDeEnvios}
     * para saber si se puede mandar otro (docs/54 seccion 6.9.3); el adaptador la resuelve contando
     * filas de {@code codigo_acceso} por {@code creado_en}.
     */
    int contarEnviados(UsuarioId usuarioId, TipoCodigo tipo, Instant desde);
}
