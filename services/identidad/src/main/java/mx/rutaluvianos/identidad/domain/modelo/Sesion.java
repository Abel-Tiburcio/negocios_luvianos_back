package mx.rutaluvianos.identidad.domain.modelo;

import mx.rutaluvianos.identidad.domain.valor.FamiliaDeSesiones;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.error.SesionRevocada;
import mx.rutaluvianos.identidad.domain.error.SesionVencida;
import mx.rutaluvianos.identidad.domain.estado.ViaDelSegundoPaso;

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
 * <p><strong>Rotacion (entrega 7b-2, docs/71 §2.3 y §2.4):</strong> cada fila pertenece a una
 * {@link #familia()} y guarda, si ya se uso, a que refresco sustituyo ({@link #reemplazadaPor()}).
 * Un refresco con {@code reemplazadaPor} no nulo que vuelve a llegar es un <strong>reuso</strong>:
 * el caso de uso revoca la familia completa. La rotacion no cambia el dispositivo ni la IP: el
 * refresco nuevo es la misma sesion con otro secreto.</p>
 *
 * <p>Como {@link Usuario} y {@link CodigoAcceso}, no lee el reloj del sistema: toda operacion que
 * depende de la hora recibe el {@link Instant}. Sin estado publico ni setters: los unicos cambios
 * que admite son {@link #revocar(Instant)} y {@link #reemplazarPor(SesionId, Instant)}.</p>
 */
public final class Sesion {

    /** Largo maximo del nombre del dispositivo: es texto para reconocer la sesion (docs/55 seccion 2.2). */
    private static final int DISPOSITIVO_MAXIMO = 120;

    private final SesionId id;
    private final UsuarioId usuarioId;
    private final String tokenHash;
    private final String dispositivo;
    private final String ip;
    private final FamiliaDeSesiones familia;
    private final Instant creadoEn;
    private final Instant expiraEn;
    private Instant revocadaEn;
    private SesionId reemplazadaPor;
    /** Con qué se pasó el segundo paso al abrir esta sesión; nulo si no se pasó (docs/83 S21). */
    private final ViaDelSegundoPaso segundoPaso;

    private Sesion(SesionId id,
                   UsuarioId usuarioId,
                   String tokenHash,
                   String dispositivo,
                   String ip,
                   FamiliaDeSesiones familia,
                   Instant creadoEn,
                   Instant expiraEn,
                   Instant revocadaEn,
                   SesionId reemplazadaPor,
                   ViaDelSegundoPaso segundoPaso) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.tokenHash = tokenHash;
        this.dispositivo = dispositivo;
        this.ip = ip;
        this.familia = familia;
        this.creadoEn = creadoEn;
        this.expiraEn = expiraEn;
        this.revocadaEn = revocadaEn;
        this.reemplazadaPor = reemplazadaPor;
        this.segundoPaso = segundoPaso;
    }

    /**
     * Abre una sesion con la vigencia del refresco ya resuelta por el borde
     * ({@code rutaluvianos.jwt.refresco-ttl} y {@code …recordarme-ttl}, docs/70 §2).
     *
     * <p>El dominio sigue siendo quien decide que una sesion <strong>vence despues de crearse</strong>
     * y quien rechaza una vigencia absurda (cero o negativa); el numero de horas viene por
     * parametro desde la configuracion (H-05c). La primera fila de una familia usa su propio id como
     * familia, igual que la migracion {@code V3} rellena las filas anteriores.</p>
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
        return abrir(id, usuarioId, tokenHash, dispositivo, ip, vigencia, ahora, null);
    }

    /**
     * Abre la sesión que nace de haber pasado el segundo paso (docs/83 S21): guarda con qué se pasó, para
     * que el refresco siga emitiendo el acceso con la marca {@code amr}. {@code via} nulo = sesión sin
     * segundo paso (la de los roles que no lo exigen).
     */
    public static Sesion abrir(SesionId id,
                               UsuarioId usuarioId,
                               String tokenHash,
                               String dispositivo,
                               String ip,
                               Duration vigencia,
                               Instant ahora,
                               ViaDelSegundoPaso via) {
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
                new FamiliaDeSesiones(id.valor()),
                ahora, ahora.plus(vigenciaValida), null, null, via);
    }

    /**
     * Reconstruye una sesion <strong>desde la base de datos</strong>, sin reabrirla.
     *
     * <p>Lo necesita el adaptador de {@code RepositorioSesiones}: sin este factory tendria que usar
     * reflexion para armar la fila de {@code sesion} (docs/39 seccion 4.1). Rechaza las filas
     * imposibles —vence antes de crearse, se revoco antes de crearse, un refresco reemplazado que
     * no esta revocado o que se reemplazo a si mismo— porque son datos corruptos (docs/55 seccion
     * 2.3).</p>
     */
    public static Sesion reconstruir(SesionId id,
                                     UsuarioId usuarioId,
                                     String tokenHash,
                                     String dispositivo,
                                     String ip,
                                     FamiliaDeSesiones familia,
                                     Instant creadoEn,
                                     Instant expiraEn,
                                     Instant revocadaEn,
                                     SesionId reemplazadaPor) {
        return reconstruir(id, usuarioId, tokenHash, dispositivo, ip, familia, creadoEn, expiraEn,
                revocadaEn, reemplazadaPor, null);
    }

    public static Sesion reconstruir(SesionId id,
                                     UsuarioId usuarioId,
                                     String tokenHash,
                                     String dispositivo,
                                     String ip,
                                     FamiliaDeSesiones familia,
                                     Instant creadoEn,
                                     Instant expiraEn,
                                     Instant revocadaEn,
                                     SesionId reemplazadaPor,
                                     ViaDelSegundoPaso segundoPaso) {
        Objects.requireNonNull(id, "El identificador de la sesión es obligatorio");
        Objects.requireNonNull(creadoEn, "La fecha de creación de la sesión es obligatoria");
        exigirUsuario(usuarioId);
        String hashLimpio = exigirHash(tokenHash);
        if (familia == null) {
            throw new SesionInvalida();
        }
        if (expiraEn == null || !expiraEn.isAfter(creadoEn)) {
            throw new SesionInvalida();
        }
        if (revocadaEn != null && revocadaEn.isBefore(creadoEn)) {
            throw new SesionInvalida();
        }
        if (reemplazadaPor != null) {
            if (reemplazadaPor.equals(id) || revocadaEn == null) {
                throw new SesionInvalida();
            }
        }
        String dispositivoLimpio = textoLimpio(dispositivo);
        if (dispositivoLimpio.length() > DISPOSITIVO_MAXIMO) {
            throw new SesionInvalida();
        }
        return new Sesion(id, usuarioId, hashLimpio, dispositivoLimpio, textoLimpio(ip),
                familia, creadoEn, expiraEn, revocadaEn, reemplazadaPor, segundoPaso);
    }

    /**
     * Crea la fila del <strong>refresco nuevo</strong> a partir de la que se esta rotando
     * (docs/71 §2.3 y §2.4).
     *
     * <p>Hereda usuario, dispositivo, IP, familia y <strong>vencimiento</strong>: usar el refresco
     * no alarga su vida (no hay sesion deslizante, docs/71 §2.6). Lo unico nuevo es el id y el hash
     * del secreto. La fila origen no se toca aqui; el caso de uso la marca con
     * {@link #reemplazarPor(SesionId, Instant)}.</p>
     *
     * @throws SesionVencida  si la sesion de origen ya vencio
     * @throws SesionRevocada si la sesion de origen ya se cerro o ya se uso
     */
    public static Sesion heredar(SesionId id, Sesion origen, String tokenHash, Instant ahora) {
        Objects.requireNonNull(id, "El identificador de la sesión nueva es obligatorio");
        Objects.requireNonNull(origen, "La sesión que se rota es obligatoria");
        Objects.requireNonNull(ahora, "La fecha de la rotación es obligatoria");
        origen.exigirVigente(ahora);
        String hashLimpio = exigirHash(tokenHash);
        return new Sesion(id, origen.usuarioId, hashLimpio, origen.dispositivo, origen.ip,
                origen.familia, ahora, origen.expiraEn, null, null, origen.segundoPaso);
    }

    /** Vigente = no revocada <strong>y</strong> no vencida (docs/55 seccion 2.3). Consulta, no lanza. */
    public boolean estaVigente(Instant ahora) {
        Objects.requireNonNull(ahora, "La fecha de consulta es obligatoria");
        return revocadaEn == null && ahora.isBefore(expiraEn);
    }

    /**
     * Exige que la sesion sirva en ese instante.
     *
     * @throws SesionRevocada si ya se cerro o ya se roto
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

    /**
     * Quema esta fila al rotar: deja constancia de que ya se uso y a que refresco sustituyo
     * (docs/71 §2.3).
     *
     * <p>El refresco reemplazado queda tambien <strong>revocado</strong>: si vuelve a llegar, el
     * caso de uso lo detecta por {@link #fueReemplazada()} y revoca la familia entera.</p>
     *
     * @throws SesionRevocada si la fila ya estaba cerrada o ya se habia usado
     */
    public void reemplazarPor(SesionId sustituto, Instant ahora) {
        Objects.requireNonNull(sustituto, "El refresco sustituto es obligatorio");
        Objects.requireNonNull(ahora, "La fecha de la rotación es obligatoria");
        if (sustituto.equals(id)) {
            throw new SesionInvalida();
        }
        if (reemplazadaPor != null || revocadaEn != null) {
            throw new SesionRevocada();
        }
        this.reemplazadaPor = sustituto;
        this.revocadaEn = ahora;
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

    /** Familia de rotacion: todos los refrescos que nacieron del mismo login (docs/71 §2.4). */
    public FamiliaDeSesiones familia() {
        return familia;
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

    /** A que refresco sustituyo este, si ya se uso (docs/71 §2.4). */
    public Optional<SesionId> reemplazadaPor() {
        return Optional.ofNullable(reemplazadaPor);
    }

    /** Ya se uso una vez: si vuelve a llegar, es reuso y hay que revocar la familia. */
    /** Con qué pasó el segundo paso esta sesión; vacío si no lo pasó (roles que no lo exigen). */
    public Optional<ViaDelSegundoPaso> segundoPaso() {
        return Optional.ofNullable(segundoPaso);
    }

    public boolean fueReemplazada() {
        return reemplazadaPor != null;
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
        return """
                Sesion[%s, usuario=%s, familia=%s, dispositivo=%s, creadoEn=%s, expiraEn=%s, \
                revocadaEn=%s, reemplazadaPor=%s]\
                """.formatted(id, usuarioId, familia, dispositivo, creadoEn, expiraEn, revocadaEn,
                reemplazadaPor);
    }
}
