package mx.rutaluvianos.identidad.application.dobles;

import java.time.Duration;
import java.time.Instant;

import mx.rutaluvianos.identidad.application.dto.TokenDeAcceso;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Emisor predecible: jwt-1, jwt-2, ... con la misma vigencia que producción (15 min).
 *
 * <p>Guarda la última petición para que la prueba pueda comprobar <strong>qué</strong> se firmó: que
 * el {@code sid} es el de la sesión que se guardó, que el {@code sub} es la persona y que el estado
 * es el suyo. Firmar de verdad es del adaptador, no de esta prueba.</p>
 */
public final class EmisorDeTokensFijo implements EmisorDeTokens {

    /** Vigencia del acceso en producción (docs/70 §2). */
    public static final Duration VIGENCIA = Duration.ofMinutes(15);

    private int secuencia;
    private SesionId ultimaSesion;
    private UsuarioId ultimoUsuario;
    private EstadoUsuario ultimoEstado;

    @Override
    public TokenDeAcceso emitir(SesionId sesionId, UsuarioId usuarioId, EstadoUsuario estado,
            Instant emitidoEn) {
        secuencia++;
        ultimaSesion = sesionId;
        ultimoUsuario = usuarioId;
        ultimoEstado = estado;
        return new TokenDeAcceso("jwt-%d".formatted(secuencia), emitidoEn.plus(VIGENCIA));
    }

    public SesionId ultimaSesion() {
        return ultimaSesion;
    }

    public UsuarioId ultimoUsuario() {
        return ultimoUsuario;
    }

    public EstadoUsuario ultimoEstado() {
        return ultimoEstado;
    }
}
