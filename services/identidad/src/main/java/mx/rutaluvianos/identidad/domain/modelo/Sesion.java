package mx.rutaluvianos.identidad.domain.modelo;

import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.error.SesionRevocada;
import mx.rutaluvianos.identidad.domain.error.SesionVencida;

/**
 * Agregado: un dispositivo conectado (docs/55 seccion 2).
 *
 * <p>Sabe de quien es, cuando vence y si ya se cerro. <strong>Nunca guarda el token en claro</strong>:
 * solo el hash que produjo la aplicacion (docs/55 secciones 2.1 y 7). Si roban la base, con el hash
 * no se puede entrar.</p>
 *
 * <p>Desde la decision 192 (docs/70 §1) el registro de esta sesion es el <strong>refresco</strong>:
 * el token de acceso es un JWT que no se guarda en ningun sitio (solo viaja al cliente). Por eso
 * {@link #expiraEn()} es el vencimiento del refresco (12 h / 30 dias) y no el del acceso (15 min),
 * que viaja en el claim {@code exp} del JWT.</p>
 *
 * <p>Como {@link Usuario} y {@link CodigoAcceso}, no lee el reloj del sistema: toda operacion que
 * depende de la hora recibe el {@link Instant}. Sin estado publico ni setters: el unico cambio que
 * admite es {@link #revocar(Instant)}.</p>
 */
public final class Sesion {

    /** Vigencia del refresco sin «recordarme» (docs/55 seccion 2.2; por defecto en application.yml). */
    private static final Duration VIGENCIA_NORMAL = Duration.ofHours(12);

    /** Vigencia cuando la persona marco "recordarme" (docs/55 seccion 2.2). */
    private static final Duration VIGENCIA_RECORDARME = Duration.ofDays(30);

    /** Largo maximo del nombre del dispositivo: es texto para reconocer la sesion (docs/55 seccion 2.2). */
    private static final int DISPOSITIVO_MAXIMO = 120;

    private final SesionId id;
    private final UsuarioId usuarioId;
    private final String tokenHash;
    private final String dispositivo;
    private final String ip;
    private final Instant creadoEn;
    private final Instant expiraEn;
    private Instant revocadaEn;

    private Sesion(SesionId id,
                   UsuarioId usuarioId,
                   String tokenHash,
                   String dispositivo,
                   String ip,
                   Instant creadoEn,
                   Instant expiraEn,
                   Instant revocadaEn) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.tokenHash = tokenHash;
        this.dispositivo = dispositivo;
        this.ip = ip;
        this.creadoEn = creadoEn;
        this.expiraEn = expiraEn;
        this.revocadaEn = revocadaEn;
    }

    /**
     * Abre una sesion con la vigencia <strong>por defecto</strong>: 12 h, o 30 dias con
     * "recordarme" (docs/55 secciones 2.2 y 2.3).
     *
     * <p>Es la variante que usan las pruebas del dominio y de persistencia. El caso de uso
     * {@code IniciarSesion} usa {@link #abrir(SesionId, UsuarioId, String, String, String, Duration,
     * Instant)}, porque desde docs/70 §2 la vigencia del refresco se configura por entorno
     * ({@code rutaluvianos.jwt.refresco-ttl}).</p>
     *
     * @param tokenHash hash del token, nunca el token en claro
     * @throws SesionInvalida si falta el usuario, el hash esta vacio o el dispositivo pasa de 120
     */
    public static Sesion abrir(SesionId id,
                               UsuarioId usuarioId,
                               String tokenHash,
                               String dispositivo,
                               String ip,
                               boolean recordarme,
                               Instant ahora) {
        return abrir(id, usuarioId, tokenHash, dispositivo, ip,
                recordarme ? VIGENCIA_RECORDARME : VIGENCIA_NORMAL, ahora);
    }

    /**
     * Abre una sesion con la vigencia del refresco ya resuelta por el borde
     * ({@code rutaluvianos.jwt.refresco-ttl} y {@code …recordarme-ttl}, docs/70 §2).
     *
     * <p>El dominio sigue siendo quien decide que una sesion <strong>vence despues de crearse</strong>
     * y quien rechaza una vigencia absurda (cero o negativa); lo unico que cambia es de donde sale el
     * numero de horas.</p>
     *
     * @param vigencia cuanto vive el refresco; obligatoria y positiva
     * @throws SesionInvalida si la vigencia falta, es cero o es negativa
     */
    public static Sesion abrir(SesionId id,
                               UsuarioId usuarioId,
                               String tokenHash,
                               String dispositivo,
                               String ip,
                               Duration vigencia,
                               Instant ahora) {
        Objects.requireNonNull(id, "El identificador de la sesión es obligatorio");
        Objects.requireNonNull(ahora, "La fecha de apertura de la sesión es obligatoria");
        exigirUsuario(usuarioId);
        String hashLimpio = exigirHash(tokenHash);
        Duration vigenciaValida = exigirVigencia(vigencia);
        String dispositivoLimpio = textoLimpio(dispositivo);
        if (dispositivoLimpio.length() > DISPOSITIVO_MAXIMO) {
            throw new SesionInvalida();
        }
        return new Sesion(id, usuarioId, hashLimpio, dispositivoLimpio, textoLimpio(ip),
                ahora, ahora.plus(vigenciaValida), null);
    }

    /**
     * Reconstruye una sesion <strong>desde la base de datos</strong>, sin reabrirla.
     *
     * <p>Lo necesita el adaptador de {@code RepositorioSesiones}: sin este factory tendria que usar
     * reflexion para armar la fila de {@code sesion} (docs/39 seccion 4.1). Rechaza las filas
     * imposibles —vence antes de crearse o se revoco antes de crearse— porque son datos corruptos
     * (docs/55 seccion 2.3).</p>
     */
    public static Sesion reconstruir(SesionId id,
                                     UsuarioId usuarioId,
                                     String tokenHash,
                                     String dispositivo,
                                     String ip,
                                     Instant creadoEn,
                                     Instant expiraEn,
                                     Instant revocadaEn) {
        Objects.requireNonNull(id, "El identificador de la sesión es obligatorio");
        Objects.requireNonNull(creadoEn, "La fecha de creación de la sesión es obligatoria");
        exigirUsuario(usuarioId);
        String hashLimpio = exigirHash(tokenHash);
        if (expiraEn == null || !expiraEn.isAfter(creadoEn)) {
            throw new SesionInvalida();
        }
        if (revocadaEn != null && revocadaEn.isBefore(creadoEn)) {
            throw new SesionInvalida();
        }
        String dispositivoLimpio = textoLimpio(dispositivo);
        if (dispositivoLimpio.length() > DISPOSITIVO_MAXIMO) {
            throw new SesionInvalida();
        }
        return new Sesion(id, usuarioId, hashLimpio, dispositivoLimpio, textoLimpio(ip),
                creadoEn, expiraEn, revocadaEn);
    }

    /** Vigente = no revocada <strong>y</strong> no vencida (docs/55 seccion 2.3). Consulta, no lanza. */
    public boolean estaVigente(Instant ahora) {
        Objects.requireNonNull(ahora, "La fecha de consulta es obligatoria");
        return revocadaEn == null && ahora.isBefore(expiraEn);
    }

    /**
     * Exige que la sesion sirva en ese instante.
     *
     * @throws SesionRevocada si ya se cerro
     * @throws SesionVencida si paso su fecha de vencimiento
     */
    public void exigirVigente(Instant ahora) {
        Objects.requireNonNull(ahora, "La fecha de consulta es obligatoria");
        if (revocadaEn != null) {
            throw new SesionRevocada();
        }
        if (!ahora.isBefore(expiraEn)) {
            throw new SesionVencida();
        }
    }

    /**
     * Cierra la sesion: el token deja de servir de inmediato (docs/55 seccion 2.3).
     *
     * @throws SesionRevocada si ya estaba cerrada
     */
    public void revocar(Instant ahora) {
        Objects.requireNonNull(ahora, "La fecha de cierre es obligatoria");
        if (revocadaEn != null) {
            throw new SesionRevocada();
        }
        revocadaEn = ahora;
    }

    public SesionId id() {
        return id;
    }

    public UsuarioId usuarioId() {
        return usuarioId;
    }

    /** El hash del token. Nunca existe un metodo que devuelva el token en claro. */
    public String tokenHash() {
        return tokenHash;
    }

    public String dispositivo() {
        return dispositivo;
    }

    public String ip() {
        return ip;
    }

    public Instant creadoEn() {
        return creadoEn;
    }

    public Instant expiraEn() {
        return expiraEn;
    }

    public Optional<Instant> revocadaEn() {
        return Optional.ofNullable(revocadaEn);
    }

    private static void exigirUsuario(UsuarioId usuarioId) {
        if (usuarioId == null) {
            throw new SesionInvalida();
        }
    }

    private static String exigirHash(String tokenHash) {
        String hashLimpio = textoLimpio(tokenHash);
        if (hashLimpio.isEmpty()) {
            throw new SesionInvalida();
        }
        return hashLimpio;
    }

    /** Una vigencia de cero o negativa cerraria la sesion antes de abrirla: es un dato imposible. */
    private static Duration exigirVigencia(Duration vigencia) {
        if (vigencia == null || vigencia.isZero() || vigencia.isNegative()) {
            throw new SesionInvalida();
        }
        return vigencia;
    }

    private static String textoLimpio(String texto) {
        return texto == null ? "" : texto.trim();
    }

    /** Nunca incluye el tokenHash ni la IP: los logs no llevan el secreto ni datos de origen. */
    @Override
    public String toString() {
        return "Sesion[%s, usuario=%s, dispositivo=%s, creadoEn=%s, expiraEn=%s, revocadaEn=%s]"
                .formatted(id, usuarioId, dispositivo, creadoEn, expiraEn, revocadaEn);
    }
}
