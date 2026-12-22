package mx.rutaluvianos.identidad.application.dobles;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import mx.rutaluvianos.identidad.application.dto.TokenDeAcceso;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.estado.ViaDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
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
    private List<AsignacionDeRol> ultimosRoles = List.of();

    @Override
    public TokenDeAcceso emitir(SesionId sesionId, UsuarioId usuarioId, EstadoUsuario estado,
            List<AsignacionDeRol> rolesVigentes, Instant emitidoEn) {
        secuencia++;
        ultimaVia = null;
        ultimaSesion = sesionId;
        ultimoUsuario = usuarioId;
        ultimoEstado = estado;
        ultimosRoles = rolesVigentes == null ? List.of() : List.copyOf(rolesVigentes);
        return new TokenDeAcceso("jwt-%d".formatted(secuencia), emitidoEn.plus(VIGENCIA));
    }

    private ViaDelSegundoPaso ultimaVia;
    private boolean huboIntermedio;

    @Override
    public TokenDeAcceso emitirConSegundoPaso(SesionId sesionId, UsuarioId usuarioId, EstadoUsuario estado,
            List<AsignacionDeRol> rolesVigentes, Instant emitidoEn, ViaDelSegundoPaso via) {
        TokenDeAcceso token = emitir(sesionId, usuarioId, estado, rolesVigentes, emitidoEn);
        ultimaVia = via;
        return token;
    }

    @Override
    public TokenDeAcceso emitirIntermedio(UsuarioId usuarioId, boolean recordarme, String dispositivo,
            Instant emitidoEn) {
        huboIntermedio = true;
        ultimoUsuario = usuarioId;
        return new TokenDeAcceso("intermedio-%d".formatted(++secuencia), emitidoEn.plus(Duration.ofMinutes(10)));
    }

    private boolean huboIntermedioDeCambio;

    @Override
    public TokenDeAcceso emitirIntermedioDeCambioDeContrasena(UsuarioId usuarioId, Instant emitidoEn) {
        huboIntermedioDeCambio = true;
        ultimoUsuario = usuarioId;
        return new TokenDeAcceso("cambio-%d".formatted(++secuencia), emitidoEn.plus(Duration.ofMinutes(10)));
    }

    public boolean huboIntermedioDeCambio() {
        return huboIntermedioDeCambio;
    }

    /** Con qué se pasó el segundo paso en el último acceso completo (null si no se pasó). */
    public ViaDelSegundoPaso ultimaVia() {
        return ultimaVia;
    }

    public boolean huboIntermedio() {
        return huboIntermedio;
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

    /** Lo que viajó en el claim: vacío si la persona no tiene roles vigentes. */
    public List<AsignacionDeRol> ultimosRoles() {
        return ultimosRoles;
    }
}
