package mx.rutaluvianos.identidad.domain.modelo;

import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.valor.CodigoId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.error.CodigoAgotado;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.error.CodigoVencido;
import mx.rutaluvianos.identidad.domain.error.CodigoYaUsado;

/**
 * Agregado: un codigo de 6 digitos que se entrego a una persona (docs/54 seccion 6).
 *
 * <p>Sabe cuando vence, cuenta los intentos fallidos y se marca usado una sola vez. Nunca guarda
 * el codigo en claro: solo su hash, que produce {@code ServicioHash} en la capa de aplicacion.</p>
 *
 * <p>Como {@link Usuario}, no lee el reloj del sistema: toda operacion recibe el {@link Instant}.</p>
 */
public final class CodigoAcceso {

    /** Mas de 5 fallos anulan el codigo: asi la fuerza bruta se agota en 5 tiros (docs/54 seccion 6.3). */
    private static final int INTENTOS_MAXIMOS = 5;

    /** Los cuatro estados con los que se habla de un codigo (docs/54 seccion 6.4). */
    private static final String USADO = "usado";
    private static final String AGOTADO = "agotado";
    private static final String VENCIDO = "vencido";
    private static final String VIGENTE = "vigente";

    private final CodigoId id;
    private final UsuarioId usuarioId;
    private final TipoCodigo tipo;
    private final String hash;
    private final Instant expiraEn;
    private final Instant creadoEn;
    private Instant usadoEn;
    private int intentos;

    private CodigoAcceso(CodigoId id,
                         UsuarioId usuarioId,
                         TipoCodigo tipo,
                         String hash,
                         Instant expiraEn,
                         Instant usadoEn,
                         int intentos,
                         Instant creadoEn) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.tipo = tipo;
        this.hash = hash;
        this.expiraEn = expiraEn;
        this.usadoEn = usadoEn;
        this.intentos = intentos;
        this.creadoEn = creadoEn;
    }

    /**
     * Crea el codigo y calcula su vencimiento segun el tipo (docs/54 secciones 6.3 y 6.4).
     *
     * @param hash hash del codigo en claro, nunca el codigo
     */
    public static CodigoAcceso generar(CodigoId id,
                                       UsuarioId usuarioId,
                                       TipoCodigo tipo,
                                       String hash,
                                       Instant ahora) {
        exigir(id, "El identificador del código es obligatorio");
        exigir(usuarioId, "El usuario del código es obligatorio");
        exigir(ahora, "La fecha de creación del código es obligatoria");
        if (tipo == null) {
            throw new CodigoInvalido();
        }
        String hashLimpio = hash == null ? "" : hash.trim();
        if (hashLimpio.isEmpty()) {
            throw new CodigoInvalido();
        }
        if (tipo.vigencia().isZero()) {
            // El tipo define su vigencia por política: hay que usar la variante que la recibe.
            throw new CodigoInvalido();
        }
        return new CodigoAcceso(id, usuarioId, tipo, hashLimpio,
                ahora.plus(tipo.vigencia()), null, 0, ahora);
    }

    /**
     * Igual que {@link #generar(CodigoId, UsuarioId, TipoCodigo, String, Instant)} pero con la
     * vigencia que decide la configuración (el código del segundo paso, decisión 256).
     */
    public static CodigoAcceso generar(CodigoId id,
                                       UsuarioId usuarioId,
                                       TipoCodigo tipo,
                                       String hash,
                                       Instant ahora,
                                       java.time.Duration vigencia) {
        exigir(id, "El identificador del código es obligatorio");
        exigir(usuarioId, "El usuario del código es obligatorio");
        exigir(ahora, "La fecha de creación del código es obligatoria");
        exigir(vigencia, "La vigencia del código es obligatoria");
        if (tipo == null || vigencia.isZero() || vigencia.isNegative()) {
            throw new CodigoInvalido();
        }
        String hashLimpio = hash == null ? "" : hash.trim();
        if (hashLimpio.isEmpty()) {
            throw new CodigoInvalido();
        }
        return new CodigoAcceso(id, usuarioId, tipo, hashLimpio, ahora.plus(vigencia), null, 0, ahora);
    }

    /**
     * Reconstruye un codigo <strong>desde la base de datos</strong>, sin marcarlo como nuevo.
     *
     * <p>Lo necesita el adaptador de {@code RepositorioCodigos}: sin este factory tendria que usar
     * reflexion para armar la fila de {@code codigo_acceso} (docs/39 seccion 4.2). Igual que
     * {@link Usuario#reconstruir}, no emite ni cambia nada.</p>
     *
     * <p>Aunque venga de la base, revisa que la fila tenga sentido: un hash vacio, un vencimiento
     * que no es posterior a la creacion, intentos negativos o un uso anterior a la creacion son
     * datos corruptos y se avisan como {@link CodigoInvalido} (docs/54 seccion 6.4).</p>
     */
    public static CodigoAcceso reconstruir(CodigoId id,
                                          UsuarioId usuarioId,
                                          TipoCodigo tipo,
                                          String hash,
                                          Instant expiraEn,
                                          Instant usadoEn,
                                          int intentos,
                                          Instant creadoEn) {
        exigir(id, "El identificador del código es obligatorio");
        exigir(usuarioId, "El usuario del código es obligatorio");
        exigir(tipo, "El tipo del código es obligatorio");
        exigir(creadoEn, "La fecha de creación del código es obligatoria");
        String hashLimpio = hash == null ? "" : hash.trim();
        if (hashLimpio.isEmpty()) {
            throw new CodigoInvalido();
        }
        if (expiraEn == null || !expiraEn.isAfter(creadoEn)) {
            throw new CodigoInvalido();
        }
        if (intentos < 0) {
            throw new CodigoInvalido();
        }
        if (usadoEn != null && usadoEn.isBefore(creadoEn)) {
            throw new CodigoInvalido();
        }
        return new CodigoAcceso(id, usuarioId, tipo, hashLimpio, expiraEn, usadoEn, intentos, creadoEn);
    }

    /**
     * Comprueba el codigo recibido y lo marca usado si coincide (docs/54 seccion 6.4).
     *
     * <p><strong>Regla dura:</strong> un hash que no coincide suma un intento <em>antes</em> de
     * lanzar el error, para que cinco tiros agoten el codigo. La comparacion usa
     * {@link MessageDigest#isEqual} para no filtrar por tiempo de respuesta.</p>
     *
     * <p>Este metodo compara dos hash <strong>ya calculados</strong>; sirve cuando la funcion de
     * hash es determinista (las pruebas con dobles). En produccion el codigo se guarda con
     * Argon2id, que lleva una sal aleatoria por codigo: para verificar hay que preguntar al puerto
     * {@code ServicioHash.coincide(codigoEnClaro, hashGuardado)} y llamar a
     * {@link #validarCon(boolean, Instant)}. Recalcular el hash y comparar cadenas nunca coincidiria.</p>
     *
     * @param hashRecibido hash del codigo que tecleo la persona
     */
    public void validar(String hashRecibido, Instant ahora) {
        validarCon(coincide(hashRecibido), ahora);
    }

    /**
     * Las mismas reglas que {@link #validar(String, Instant)}, pero recibe el resultado de la
     * comparacion del codigo, que hace infraestructura mediante {@code ServicioHash}.
     *
     * <p>El dominio no sabe de sales ni de Argon2id; solo decide el estado del codigo: usado,
     * agotado, vencido o valido. Si {@code coincide} es {@code false}, suma un intento y falla.</p>
     */
    public void validarCon(boolean coincide, Instant ahora) {
        exigir(ahora, "La fecha de validación del código es obligatoria");
        if (usadoEn != null) {
            throw new CodigoYaUsado();
        }
        if (intentos >= INTENTOS_MAXIMOS) {
            throw new CodigoAgotado();
        }
        if (!ahora.isBefore(expiraEn)) {
            throw new CodigoVencido();
        }
        if (!coincide) {
            intentos++;
            throw new CodigoInvalido();
        }
        usadoEn = ahora;
    }

    /** Solo consulta: sirve un codigo sin usar, sin agotar y antes de su vencimiento. */
    public boolean estaVigente(Instant ahora) {
        exigir(ahora, "La fecha de consulta es obligatoria");
        return usadoEn == null
                && intentos < INTENTOS_MAXIMOS
                && ahora.isBefore(expiraEn);
    }

    /** Para decir "te quedan 3 intentos": nunca baja de cero. */
    public int intentosRestantes() {
        return Math.max(0, INTENTOS_MAXIMOS - intentos);
    }

    /**
     * Como esta el codigo en ese instante: {@code usado}, {@code agotado}, {@code vencido} o
     * {@code vigente}, en ese orden (docs/54 seccion 6.4).
     *
     * <p>Hace falta la fecha: sin ella no se puede saber si vencio, y llamar "vigente" a un codigo
     * vencido es la misma mentira que llamarlo asi cuando ya se agotaron sus intentos.</p>
     */
    public String estado(Instant ahora) {
        exigir(ahora, "La fecha de consulta es obligatoria");
        String sinVencimiento = estadoSinConsultarLaFecha();
        if (VIGENTE.equals(sinVencimiento) && !ahora.isBefore(expiraEn)) {
            return VENCIDO;
        }
        return sinVencimiento;
    }

    public CodigoId id() {
        return id;
    }

    public UsuarioId usuarioId() {
        return usuarioId;
    }

    public TipoCodigo tipo() {
        return tipo;
    }

    public String hash() {
        return hash;
    }

    public Instant expiraEn() {
        return expiraEn;
    }

    public Optional<Instant> usadoEn() {
        return Optional.ofNullable(usadoEn);
    }

    public int intentos() {
        return intentos;
    }

    public Instant creadoEn() {
        return creadoEn;
    }

    /** Comparacion en tiempo constante; un hash nulo cuenta como no coincidente. */
    private boolean coincide(String hashRecibido) {
        if (hashRecibido == null) {
            return false;
        }
        return MessageDigest.isEqual(
                hash.getBytes(StandardCharsets.UTF_8),
                hashRecibido.getBytes(StandardCharsets.UTF_8));
    }

    /** Dato obligatorio ausente: es un error de programacion, no del usuario. */
    private static void exigir(Object valor, String mensaje) {
        if (valor == null) {
            throw new IllegalArgumentException(mensaje);
        }
    }

    /** Nunca incluye el hash: los logs no llevan el secreto ni su derivado. */
    @Override
    public String toString() {
        return "CodigoAcceso[%s, %s, %s, intentos=%s, expiraEn=%s]"
                .formatted(id, tipo, estadoSinConsultarLaFecha(), intentos, expiraEn);
    }

    /**
     * Estado que se puede ver sin reloj: {@code usado}, {@code agotado} o {@code vigente}.
     * El "vigente" solo dice que no se uso ni se agoto; para saber si ademas vencio hace falta
     * {@link #estado(Instant)}, por eso el vencimiento se imprime al lado en {@code toString}.
     */
    private String estadoSinConsultarLaFecha() {
        if (usadoEn != null) {
            return USADO;
        }
        return intentos >= INTENTOS_MAXIMOS ? AGOTADO : VIGENTE;
    }
}
