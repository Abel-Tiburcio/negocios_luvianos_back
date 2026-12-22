package mx.rutaluvianos.identidad.domain.modelo;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import mx.rutaluvianos.identidad.domain.error.AmbitoInvalido;
import mx.rutaluvianos.identidad.domain.error.InvitacionInvalida;
import mx.rutaluvianos.identidad.domain.error.RolInvalido;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;
import mx.rutaluvianos.identidad.domain.estado.EstadoInvitacion;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.instantanea.EstadoDeLaInvitacion;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.InvitacionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Una invitación para que una persona reciba un rol (decisiones 218, 234, 257 y 258; docs/83 §4).
 *
 * <p>Java puro. Guarda <strong>solo el hash</strong> del valor del enlace, nunca el valor: con este
 * objeto en la mano no se puede reconstruir ningún enlace (I10, I15). Quién puede invitar a qué lo
 * decide {@code ReglasDeInvitacion}; aquí vive lo que es verdad de la invitación misma: nace
 * {@code PENDIENTE}, dura lo que dure su vigencia y solo se acepta una vez.</p>
 *
 * <p>Los únicos roles que se dan por invitación son los de plataforma sin admin —{@code operador},
 * {@code soporte}, {@code cobranza}— y los de negocio sin dueño —{@code encargado}, {@code empleado}—:
 * hay un solo admin en el MVP (decisión 234) y el dueño nace con el negocio, no por invitación.</p>
 */
public final class Invitacion {

    /** Los roles que se pueden dar por invitación; cualquier otro es {@link RolInvalido}. */
    private static final Set<Rol> INVITABLES = Set.of(
            Rol.OPERADOR, Rol.SOPORTE, Rol.COBRANZA, Rol.ENCARGADO, Rol.EMPLEADO);

    private final InvitacionId id;
    private final Correo correo;
    private final Rol rol;
    private final UUID negocioId;
    private final UUID invitadoPor;
    private final String tokenHash;
    private final Instant creadoEn;
    private final Instant venceEn;
    private EstadoInvitacion estado;
    private Instant aceptadaEn;
    private UUID usuarioId;
    private Instant actualizadoEn;

    private Invitacion(EstadoDeLaInvitacion datos) {
        this.id = datos.id();
        this.correo = datos.correo();
        this.rol = datos.rol();
        this.negocioId = datos.negocioId();
        this.invitadoPor = datos.invitadoPor();
        this.tokenHash = datos.tokenHash();
        this.creadoEn = datos.creadoEn();
        this.venceEn = datos.venceEn();
        this.estado = datos.estado();
        this.aceptadaEn = datos.aceptadaEn();
        this.usuarioId = datos.usuarioId();
        this.actualizadoEn = datos.actualizadoEn();
    }

    /** ¿Este rol se puede dar por invitación? (techo del catálogo; los permisos de quién invita son aparte). */
    public static boolean esInvitable(Rol rol) {
        return rol != null && INVITABLES.contains(rol);
    }

    /**
     * Regla 5 de docs/69 §6, la misma que {@code AsignacionDeRol}: un rol de negocio exige negocio y uno
     * que no lo es no lo admite. Se comprueba <strong>antes</strong> que los permisos: un ámbito mal
     * escrito es un error de la petición, no de quién la hace.
     */
    public static void exigirAmbito(Rol rol, UUID negocioId) {
        exigir(rol, "El rol es obligatorio");
        if (rol.ambito().exigeNegocio() && negocioId == null) {
            throw new AmbitoInvalido("El rol de %s necesita un negocio".formatted(rol.etiqueta()));
        }
        if (!rol.ambito().exigeNegocio() && negocioId != null) {
            throw new AmbitoInvalido("El rol de %s no se ata a un negocio".formatted(rol.etiqueta()));
        }
    }

    /**
     * Crea la invitación {@code PENDIENTE}.
     *
     * @param tokenHash huella (SHA-256) del valor del enlace; el valor no entra al dominio
     * @param vigencia  cuánto dura el enlace (48 h, decisión 257; es configuración, no una constante)
     */
    public static Invitacion invitar(InvitacionId id, Correo correo, Rol rol, UUID negocioId,
            UUID invitadoPor, String tokenHash, Instant ahora, Duration vigencia) {
        exigir(id, "El identificador de la invitación es obligatorio");
        exigir(correo, "El correo de la invitación es obligatorio");
        exigir(rol, "El rol es obligatorio");
        exigir(invitadoPor, "Quién invita es obligatorio");
        exigir(ahora, "La fecha de la invitación es obligatoria");
        exigir(vigencia, "La vigencia de la invitación es obligatoria");
        if (tokenHash == null || tokenHash.isBlank()) {
            throw new TransicionInvalida("La huella del enlace es obligatoria");
        }
        if (vigencia.isZero() || vigencia.isNegative()) {
            throw new TransicionInvalida("La vigencia de la invitación tiene que ser positiva");
        }
        if (!esInvitable(rol)) {
            throw new RolInvalido("El rol de %s no se da por invitación".formatted(rol.etiqueta()));
        }
        exigirAmbito(rol, negocioId);
        return new Invitacion(new EstadoDeLaInvitacion(id, correo, rol, negocioId, invitadoPor,
                tokenHash.trim(), ahora, ahora.plus(vigencia), EstadoInvitacion.PENDIENTE, null, null,
                ahora));
    }

    /** Reconstruye lo guardado, con las mismas invariantes; un estado incoherente es un dato corrupto. */
    public static Invitacion reconstruir(EstadoDeLaInvitacion datos) {
        exigir(datos, "Los datos de la invitación son obligatorios");
        exigir(datos.id(), "El identificador de la invitación es obligatorio");
        exigir(datos.correo(), "El correo de la invitación es obligatorio");
        exigir(datos.rol(), "El rol es obligatorio");
        exigir(datos.invitadoPor(), "Quién invita es obligatorio");
        exigir(datos.tokenHash(), "La huella del enlace es obligatoria");
        exigir(datos.creadoEn(), "La fecha de creación es obligatoria");
        exigir(datos.venceEn(), "La fecha de vencimiento es obligatoria");
        exigir(datos.estado(), "El estado de la invitación es obligatorio");
        exigir(datos.actualizadoEn(), "La fecha de actualización es obligatoria");
        exigirAmbito(datos.rol(), datos.negocioId());
        if (!datos.venceEn().isAfter(datos.creadoEn())) {
            throw new TransicionInvalida("La invitación tiene que vencer después de crearse");
        }
        boolean aceptada = datos.estado() == EstadoInvitacion.ACEPTADA;
        if (aceptada != (datos.aceptadaEn() != null && datos.usuarioId() != null)
                || (!aceptada && (datos.aceptadaEn() != null || datos.usuarioId() != null))) {
            throw new TransicionInvalida("Solo una invitación aceptada trae quién y cuándo la aceptó");
        }
        return new Invitacion(datos);
    }

    // ------------------------------------------------------------------
    // Consultas
    // ------------------------------------------------------------------

    /** Se puede aceptar ahora: sigue {@code PENDIENTE} y no ha llegado su vencimiento (exclusivo). */
    public boolean estaVigente(Instant ahora) {
        exigir(ahora, "La fecha de consulta es obligatoria");
        return estado == EstadoInvitacion.PENDIENTE && venceEn.isAfter(ahora);
    }

    /**
     * ¿La huella del enlace presentado es la de esta invitación? Compara en <strong>tiempo constante</strong>
     * ({@link MessageDigest#isEqual}): cuánto tarda no depende de en qué posición empiezan a diferir.
     */
    public boolean coincideConHuella(String huella) {
        if (huella == null) {
            return false;
        }
        return MessageDigest.isEqual(
                tokenHash.getBytes(StandardCharsets.UTF_8), huella.getBytes(StandardCharsets.UTF_8));
    }

    /** ¿Va dirigida a este correo? Es lo que impide aceptar con la sesión de otra persona (I19). */
    public boolean esPara(Correo otro) {
        return correo.mismoQue(otro);
    }

    /**
     * Exige que se pueda aceptar ahora. Un enlace aceptado, anulado, vencido o ya gastado dan
     * <strong>el mismo</strong> {@link InvitacionInvalida}: no se distingue por qué no sirve.
     */
    public void exigirVigente(Instant ahora) {
        if (!estaVigente(ahora)) {
            throw new InvitacionInvalida();
        }
    }

    // ------------------------------------------------------------------
    // Cambios de estado
    // ------------------------------------------------------------------

    /** Anular antes de que se acepte (I14, I8). Idempotente; una aceptada o vencida ya no se anula. */
    public void anular(Instant ahora) {
        exigir(ahora, "La fecha de anulación es obligatoria");
        if (estado == EstadoInvitacion.ANULADA) {
            return;
        }
        if (estado.esFinal()) {
            throw new TransicionInvalida("Esa invitación ya no se puede anular");
        }
        estado = EstadoInvitacion.ANULADA;
        actualizadoEn = ahora;
    }

    /** La acepta esa cuenta; solo vale una vez y solo si sigue vigente. */
    public void aceptar(UsuarioId quien, Instant ahora) {
        exigir(quien, "Quién acepta es obligatorio");
        exigirVigente(ahora);
        estado = EstadoInvitacion.ACEPTADA;
        aceptadaEn = ahora;
        usuarioId = quien.valor();
        actualizadoEn = ahora;
    }

    // ------------------------------------------------------------------
    // Accesores
    // ------------------------------------------------------------------

    public InvitacionId id() {
        return id;
    }

    public Correo correo() {
        return correo;
    }

    public Rol rol() {
        return rol;
    }

    public Optional<UUID> negocioId() {
        return Optional.ofNullable(negocioId);
    }

    public UUID invitadoPor() {
        return invitadoPor;
    }

    /** La huella, no el valor del enlace; es lo que se guarda. */
    public String huellaDelEnlace() {
        return tokenHash;
    }

    public Instant creadoEn() {
        return creadoEn;
    }

    public Instant venceEn() {
        return venceEn;
    }

    public EstadoInvitacion estado() {
        return estado;
    }

    public Optional<Instant> aceptadaEn() {
        return Optional.ofNullable(aceptadaEn);
    }

    public Optional<UUID> usuarioId() {
        return Optional.ofNullable(usuarioId);
    }

    public Instant actualizadoEn() {
        return actualizadoEn;
    }

    private static void exigir(Object valor, String mensaje) {
        if (valor == null) {
            throw new TransicionInvalida(mensaje);
        }
    }

    /** Sin correo ni huella: identifica la invitación y su rol, nada más. */
    @Override
    public String toString() {
        return "Invitacion[%s, %s, %s]".formatted(id, rol.codigo(), estado.etiqueta());
    }

    @Override
    public boolean equals(Object otro) {
        return otro instanceof Invitacion invitacion && Objects.equals(id, invitacion.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
