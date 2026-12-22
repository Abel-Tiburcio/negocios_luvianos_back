package mx.rutaluvianos.identidad.domain.modelo;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.error.SegundoPasoBloqueado;
import mx.rutaluvianos.identidad.domain.estado.EstadoDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.estado.MetodoDeSegundoPaso;
import mx.rutaluvianos.identidad.domain.politica.PoliticaDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.politica.Totp;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Agregado: el segundo paso de UNA persona del equipo de plataforma (decisión 231, docs/83 §3).
 *
 * <p>Guarda qué método eligió ({@link MetodoDeSegundoPaso}), si ya lo demostró
 * ({@link EstadoDelSegundoPaso}), el último paso de TOTP aceptado (para no reutilizar un código), los
 * intentos fallidos y hasta cuándo está bloqueado. El secreto de la app se guarda <strong>ya
 * cifrado</strong>: el dominio no sabe cifrar y nunca ve el cifrado; quien verifica le pasa el secreto
 * en claro solo durante la comparación.</p>
 *
 * <p>Como el resto del dominio, no lee el reloj: toda operación recibe el instante.</p>
 */
public final class SegundoPaso {

    /** «Ningún paso aceptado todavía»: menor que cualquier paso real. */
    public static final long SIN_PASO = -1L;

    private final UsuarioId usuarioId;
    private final MetodoDeSegundoPaso metodo;
    private final String secretoCifrado;
    private final Instant creadoEn;
    private EstadoDelSegundoPaso estado;
    private long ultimoPaso;
    private int intentosFallidos;
    private Instant bloqueadoHasta;
    private Instant activadoEn;
    private Instant actualizadoEn;
    private long version;

    private SegundoPaso(UsuarioId usuarioId, MetodoDeSegundoPaso metodo, EstadoDelSegundoPaso estado,
            String secretoCifrado, long ultimoPaso, int intentosFallidos, Instant bloqueadoHasta,
            Instant creadoEn, Instant activadoEn, Instant actualizadoEn, long version) {
        this.usuarioId = usuarioId;
        this.metodo = metodo;
        this.estado = estado;
        this.secretoCifrado = secretoCifrado;
        this.ultimoPaso = ultimoPaso;
        this.intentosFallidos = intentosFallidos;
        this.bloqueadoHasta = bloqueadoHasta;
        this.creadoEn = creadoEn;
        this.activadoEn = activadoEn;
        this.actualizadoEn = actualizadoEn;
        this.version = version;
    }

    /** La persona pidió usar una app autenticadora: queda PENDIENTE hasta que escriba un código bueno. */
    public static SegundoPaso iniciarApp(UsuarioId usuarioId, String secretoCifrado, Instant ahora) {
        Objects.requireNonNull(usuarioId, "El usuario es obligatorio");
        Objects.requireNonNull(ahora, "La fecha es obligatoria");
        if (secretoCifrado == null || secretoCifrado.isBlank()) {
            throw new IllegalArgumentException("El secreto cifrado es obligatorio para la app");
        }
        return new SegundoPaso(usuarioId, MetodoDeSegundoPaso.APP, EstadoDelSegundoPaso.PENDIENTE,
                secretoCifrado, SIN_PASO, 0, null, ahora, null, ahora, 0);
    }

    /** La persona pidió el código por correo: no hay secreto que guardar. */
    public static SegundoPaso iniciarCorreo(UsuarioId usuarioId, Instant ahora) {
        Objects.requireNonNull(usuarioId, "El usuario es obligatorio");
        Objects.requireNonNull(ahora, "La fecha es obligatoria");
        return new SegundoPaso(usuarioId, MetodoDeSegundoPaso.CORREO, EstadoDelSegundoPaso.PENDIENTE,
                null, SIN_PASO, 0, null, ahora, null, ahora, 0);
    }

    /** Reconstruye desde la base; revisa que la fila tenga sentido. */
    public static SegundoPaso reconstruir(UsuarioId usuarioId, MetodoDeSegundoPaso metodo,
            EstadoDelSegundoPaso estado, String secretoCifrado, long ultimoPaso, int intentosFallidos,
            Instant bloqueadoHasta, Instant creadoEn, Instant activadoEn, Instant actualizadoEn,
            long version) {
        Objects.requireNonNull(usuarioId, "El usuario es obligatorio");
        Objects.requireNonNull(metodo, "El método es obligatorio");
        Objects.requireNonNull(estado, "El estado es obligatorio");
        Objects.requireNonNull(creadoEn, "La fecha de creación es obligatoria");
        Objects.requireNonNull(actualizadoEn, "La fecha de actualización es obligatoria");
        boolean haySecreto = secretoCifrado != null && !secretoCifrado.isBlank();
        if ((metodo == MetodoDeSegundoPaso.APP) != haySecreto) {
            throw new IllegalArgumentException("Solo el método de app lleva secreto, y siempre lo lleva");
        }
        if ((estado == EstadoDelSegundoPaso.ACTIVO) != (activadoEn != null)) {
            throw new IllegalArgumentException("Un segundo paso está activo si y solo si tiene fecha de activación");
        }
        if (intentosFallidos < 0) {
            throw new IllegalArgumentException("Los intentos fallidos no pueden ser negativos");
        }
        return new SegundoPaso(usuarioId, metodo, estado, haySecreto ? secretoCifrado : null,
                ultimoPaso, intentosFallidos, bloqueadoHasta, creadoEn, activadoEn, actualizadoEn, version);
    }

    // ------------------------------------------------------------------
    // Bloqueo
    // ------------------------------------------------------------------

    public boolean estaBloqueado(Instant ahora) {
        Objects.requireNonNull(ahora, "La fecha es obligatoria");
        return bloqueadoHasta != null && ahora.isBefore(bloqueadoHasta);
    }

    /** Mientras dure el bloqueo ni el código correcto sirve (decisión 256). */
    public void exigirNoBloqueado(Instant ahora) {
        if (estaBloqueado(ahora)) {
            throw new SegundoPasoBloqueado(Duration.between(ahora, bloqueadoHasta));
        }
    }

    /**
     * Anota un código incorrecto (docs/83 S10). Al llegar al límite configurado bloquea (S11).
     *
     * @return {@code true} si <strong>este</strong> fallo fue el que impuso el bloqueo
     */
    public boolean registrarFallo(Instant ahora, PoliticaDelSegundoPaso politica) {
        Objects.requireNonNull(ahora, "La fecha es obligatoria");
        Objects.requireNonNull(politica, "La política es obligatoria");
        if (bloqueadoHasta != null && !ahora.isBefore(bloqueadoHasta)) {
            // El bloqueo venció: empieza una cuenta nueva.
            bloqueadoHasta = null;
            intentosFallidos = 0;
        }
        intentosFallidos++;
        actualizadoEn = ahora;
        if (intentosFallidos >= politica.intentosMaximos()) {
            bloqueadoHasta = ahora.plus(politica.bloqueo());
            intentosFallidos = 0;
            return true;
        }
        return false;
    }

    /** Un código bueno: limpia la cuenta y, si estaba PENDIENTE, lo activa. */
    public void registrarExito(Instant ahora) {
        Objects.requireNonNull(ahora, "La fecha es obligatoria");
        intentosFallidos = 0;
        bloqueadoHasta = null;
        actualizadoEn = ahora;
        if (estado == EstadoDelSegundoPaso.PENDIENTE) {
            estado = EstadoDelSegundoPaso.ACTIVO;
            activadoEn = ahora;
        }
    }

    // ------------------------------------------------------------------
    // TOTP
    // ------------------------------------------------------------------

    /**
     * Comprueba el código de la app contra el secreto y, si coincide, recuerda su paso para que no se
     * pueda usar otra vez (S8 y S9). No toca los intentos: eso lo decide quien llama con
     * {@link #registrarExito} o {@link #registrarFallo}.
     *
     * @param secretoEnClaro el secreto ya descifrado por quien lo guarda; solo vive durante esta llamada
     * @return {@code true} si el código es de la ventana y no se había usado
     */
    public boolean aceptarCodigoDeApp(String codigo, byte[] secretoEnClaro, Instant ahora,
            PoliticaDelSegundoPaso politica) {
        Objects.requireNonNull(secretoEnClaro, "El secreto es obligatorio");
        Objects.requireNonNull(politica, "La política es obligatoria");
        if (metodo != MetodoDeSegundoPaso.APP) {
            return false;
        }
        var paso = Totp.pasoQueCoincide(secretoEnClaro, codigo, ahora, politica.pasoTotp(),
                politica.ventanaTotp(), PoliticaDelSegundoPaso.DIGITOS, ultimoPaso);
        if (paso.isEmpty()) {
            return false;
        }
        ultimoPaso = paso.getAsLong();
        return true;
    }

    // ------------------------------------------------------------------
    // Consultas
    // ------------------------------------------------------------------

    public UsuarioId usuarioId() {
        return usuarioId;
    }

    public MetodoDeSegundoPaso metodo() {
        return metodo;
    }

    public EstadoDelSegundoPaso estado() {
        return estado;
    }

    public boolean estaActivo() {
        return estado == EstadoDelSegundoPaso.ACTIVO;
    }

    /** El secreto, todavía cifrado; vacío para el método de correo. */
    public Optional<String> secretoCifrado() {
        return Optional.ofNullable(secretoCifrado);
    }

    public long ultimoPaso() {
        return ultimoPaso;
    }

    public int intentosFallidos() {
        return intentosFallidos;
    }

    public Optional<Instant> bloqueadoHasta() {
        return Optional.ofNullable(bloqueadoHasta);
    }

    public Instant creadoEn() {
        return creadoEn;
    }

    public Optional<Instant> activadoEn() {
        return Optional.ofNullable(activadoEn);
    }

    public Instant actualizadoEn() {
        return actualizadoEn;
    }

    /**
     * Al reemplazar un segundo paso PENDIENTE por otro (se cambió de método o se pidió un secreto nuevo)
     * la cuenta de fallos y el bloqueo se conservan: si no, reconfigurar sería la forma de ponerlos en
     * cero (docs/83 S11).
     */
    public void conservarContadoresDe(SegundoPaso anterior) {
        Objects.requireNonNull(anterior, "El segundo paso anterior es obligatorio");
        this.intentosFallidos = anterior.intentosFallidos;
        this.bloqueadoHasta = anterior.bloqueadoHasta;
        this.version = anterior.version;
    }

    /** Versión que leyó el adaptador, para el bloqueo optimista; no es una regla de negocio. */
    public long version() {
        return version;
    }

    public void anotarVersion(long nueva) {
        this.version = nueva;
    }

    /** Sin secreto ni contadores sensibles: un log con esto no regala nada. */
    @Override
    public String toString() {
        return "SegundoPaso[usuario=%s, metodo=%s, estado=%s]".formatted(usuarioId, metodo, estado);
    }
}
