package mx.rutaluvianos.identidad.domain.modelo;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.error.CodigoYaUsado;
import mx.rutaluvianos.identidad.domain.valor.CodigoDeRecuperacionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Un código de recuperación del segundo paso (docs/52 §2 y §6, docs/83 S12 a S15).
 *
 * <p>Sirve <strong>una sola vez</strong> y solo se conoce su <strong>hash</strong>: el código en claro
 * se le entrega a la persona al configurar y no se puede volver a ver (S14).</p>
 */
public final class CodigoDeRecuperacion {

    private final CodigoDeRecuperacionId id;
    private final UsuarioId usuarioId;
    private final String hash;
    private final Instant creadoEn;
    private Instant usadoEn;

    private CodigoDeRecuperacion(CodigoDeRecuperacionId id, UsuarioId usuarioId, String hash,
            Instant creadoEn, Instant usadoEn) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.hash = hash;
        this.creadoEn = creadoEn;
        this.usadoEn = usadoEn;
    }

    public static CodigoDeRecuperacion nuevo(CodigoDeRecuperacionId id, UsuarioId usuarioId,
            String hash, Instant ahora) {
        return reconstruir(id, usuarioId, hash, ahora, null);
    }

    public static CodigoDeRecuperacion reconstruir(CodigoDeRecuperacionId id, UsuarioId usuarioId,
            String hash, Instant creadoEn, Instant usadoEn) {
        Objects.requireNonNull(id, "El identificador es obligatorio");
        Objects.requireNonNull(usuarioId, "El usuario es obligatorio");
        Objects.requireNonNull(creadoEn, "La fecha de creación es obligatoria");
        if (hash == null || hash.isBlank()) {
            throw new IllegalArgumentException("El hash del código de recuperación es obligatorio");
        }
        return new CodigoDeRecuperacion(id, usuarioId, hash.trim(), creadoEn, usadoEn);
    }

    /**
     * Lo que escribe la persona, en la forma en que se compara: sin espacios ni guiones y en
     * mayúsculas. Así {@code abcde-fghjk} y {@code ABCDE FGHJK} son el mismo código.
     */
    public static String normalizar(String escrito) {
        if (escrito == null) {
            return "";
        }
        return escrito.replace("-", "").replaceAll("\\s", "").toUpperCase(Locale.ROOT);
    }

    /** Lo gasta; un código ya gastado no vuelve a servir (S13). */
    public void gastar(Instant ahora) {
        Objects.requireNonNull(ahora, "La fecha es obligatoria");
        if (usadoEn != null) {
            throw new CodigoYaUsado();
        }
        usadoEn = ahora;
    }

    public boolean estaGastado() {
        return usadoEn != null;
    }

    public CodigoDeRecuperacionId id() {
        return id;
    }

    public UsuarioId usuarioId() {
        return usuarioId;
    }

    public String hash() {
        return hash;
    }

    public Instant creadoEn() {
        return creadoEn;
    }

    public Optional<Instant> usadoEn() {
        return Optional.ofNullable(usadoEn);
    }

    /** Nunca el hash: ni siquiera un hash se imprime. */
    @Override
    public String toString() {
        return "CodigoDeRecuperacion[%s, usuario=%s, gastado=%s]".formatted(id, usuarioId, estaGastado());
    }
}
