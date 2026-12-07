package mx.rutaluvianos.identidad.domain.modelo;

import java.time.Instant;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.identidad.domain.estado.Ambito;
import mx.rutaluvianos.identidad.domain.estado.EstadoRol;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.error.AmbitoInvalido;
import mx.rutaluvianos.identidad.domain.error.RolInvalido;
import mx.rutaluvianos.identidad.domain.error.RolYaAsignado;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;
import mx.rutaluvianos.identidad.domain.instantanea.EstadoDelRol;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Una fila de {@code usuario_rol}: <strong>qué es una persona en un ámbito</strong> (docs/69 §0 y §4).
 *
 * <p>Java puro: sin Spring, sin JPA, sin HTTP. No es un objeto de valor —tiene identidad y cambia de
 * estado— pero tampoco es el agregado raíz del servicio: el agregado raíz sigue siendo
 * {@link Usuario}. Esta clase es la raíz de <em>su</em> consistencia: nadie cambia su estado sin pasar
 * por {@link #revocar(Instant)} o {@link #suspender(Instant)}.</p>
 *
 * <p><strong>Qué garantiza, y por qué aquí:</strong></p>
 * <ul>
 *   <li><strong>Regla 5</strong> — un rol de negocio exige negocio y uno que no lo es, no lo admite
 *       ({@link AmbitoInvalido}). Se comprueba en la fábrica, no al guardar: un objeto que existe es
 *       un objeto coherente. La base lo repite en {@code chk_usuario_rol_ambito}.</li>
 *   <li><strong>Regla 6</strong> — no hay dos roles {@code ACTIVO} iguales en el mismo ámbito
 *       ({@link RolYaAsignado}). Se comprueba con {@link #exigirQueNoChoqueCon(Collection)}, que el
 *       caso de uso llama con lo que devuelve el repositorio; la base lo repite con el índice único
 *       parcial, por si dos peticiones entran a la vez.</li>
 *   <li><strong>Regla 7</strong> — revocar <strong>no borra</strong>: deja {@code REVOCADO} y la fecha
 *       de fin, para poder auditar después quién podía qué (docs/43 §6, docs/69 §6).</li>
 * </ul>
 *
 * <p><strong>Dos tiempos además de {@code desde}/{@code hasta}:</strong> {@code creadoEn} y
 * {@code actualizadoEn} viajan en el agregado porque la migración V4 los exige y el mapeador no puede
 * inventarse la hora (el dominio tampoco tiene reloj: siempre la recibe). No son reglas de negocio,
 * solo el rastro de cuándo nació y cuándo se tocó el registro.</p>
 *
 * <p>Toda operación que cambia el estado exige la fecha ({@link Instant}); no hay sobrecargas que la
 * omitan, igual que en {@link Usuario}.</p>
 */
public final class AsignacionDeRol {

    private final AsignacionDeRolId id;
    private final UsuarioId usuarioId;
    private final UUID negocioId;
    private final Rol rol;
    private final Instant desde;
    private final UUID asignadoPor;
    private final Instant creadoEn;
    private EstadoRol estado;
    private Instant hasta;
    private Instant actualizadoEn;
    private long version;

    private AsignacionDeRol(AsignacionDeRolId id,
                            UsuarioId usuarioId,
                            UUID negocioId,
                            Rol rol,
                            Instant desde,
                            UUID asignadoPor,
                            Instant creadoEn,
                            Instant actualizadoEn) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.negocioId = negocioId;
        this.rol = rol;
        this.desde = desde;
        this.asignadoPor = asignadoPor;
        this.creadoEn = creadoEn;
        this.actualizadoEn = actualizadoEn;
        this.estado = EstadoRol.ACTIVO;
    }

    /**
     * Da un rol a una persona: nace {@code ACTIVO} y con su ámbito ya validado.
     *
     * @param negocioId  obligatorio para los roles de negocio ({@link Ambito#NEGOCIO}) y prohibido para
     *                   el resto — es la regla 5 del §6 de docs/69
     * @param asignadoPor quién lo dio ({@code null} si lo dio el sistema); solo se guarda para auditar
     * @param hasta      {@code null} = indefinido; si viene, tiene que ser posterior a {@code desde}
     */
    public static AsignacionDeRol asignar(AsignacionDeRolId id,
                                          UsuarioId usuarioId,
                                          UUID negocioId,
                                          Rol rol,
                                          UUID asignadoPor,
                                          Instant desde,
                                          Instant hasta) {
        exigir(id, "El identificador de la asignación es obligatorio");
        exigir(usuarioId, "El usuario del rol es obligatorio");
        exigir(rol, "El rol es obligatorio");
        exigir(desde, "La fecha de inicio del rol es obligatoria");
        exigirAmbito(rol, negocioId);
        exigirVigencia(desde, hasta);

        AsignacionDeRol asignacion = new AsignacionDeRol(
                id, usuarioId, negocioId, rol, desde, asignadoPor, desde, desde);
        asignacion.hasta = hasta;
        return asignacion;
    }

    /**
     * Reconstruye una asignación <strong>desde lo guardado</strong>, con su estado y su rastro.
     *
     * <p>No la deja siempre {@code ACTIVO}: una revocada tiene que seguir siendo revocada al leerla, o
     * revocar no serviría de nada. Vuelve a exigir las mismas invariantes que {@link #asignar}, más la
     * coherencia del estado: un {@code REVOCADO} sin fecha de fin, o una vigencia imposible, son datos
     * corruptos y se rechazan en vez de adivinar.</p>
     */
    public static AsignacionDeRol reconstruir(EstadoDelRol datos) {
        exigir(datos, "Los datos del rol son obligatorios");
        exigir(datos.id(), "El identificador de la asignación es obligatorio");
        exigir(datos.usuarioId(), "El usuario del rol es obligatorio");
        exigir(datos.rol(), "El rol es obligatorio");
        exigir(datos.estado(), "El estado del rol es obligatorio");
        exigir(datos.desde(), "La fecha de inicio del rol es obligatoria");
        exigir(datos.creadoEn(), "La fecha de creación es obligatoria");
        exigir(datos.actualizadoEn(), "La fecha de actualización es obligatoria");
        exigirAmbito(datos.rol(), datos.negocioId());
        exigirVigencia(datos.desde(), datos.hasta());

        AsignacionDeRol asignacion = new AsignacionDeRol(
                datos.id(), datos.usuarioId(), datos.negocioId(), datos.rol(), datos.desde(),
                datos.asignadoPor(), datos.creadoEn(), datos.actualizadoEn());
        asignacion.estado = datos.estado();
        asignacion.hasta = datos.hasta();
        asignacion.version = datos.version();
        asignacion.exigirCoherenciaDeEstado();
        return asignacion;
    }

    // ------------------------------------------------------------------
    // Cambios de estado
    // ------------------------------------------------------------------

    /**
     * Quita el rol (regla 7): pasa a {@code REVOCADO} y cierra la vigencia con la fecha del momento.
     *
     * <p>No borra el registro y <strong>no</strong> acorta un fin que ya estaba antes: si el rol vencía
     * el viernes y se revoca el lunes, el fin sigue siendo el viernes, porque fue lo que se pactó.
     * Idempotente: revocar dos veces no cambia la fecha ya puesta ni falla.</p>
     */
    public void revocar(Instant ahora) {
        exigir(ahora, "La fecha de revocación es obligatoria");
        if (estado.esTerminal()) {
            return;
        }
        estado = EstadoRol.REVOCADO;
        // Se queda con el fin más temprano: si ya había uno pactado se respeta, y si era abierto se
        // cierra ahora. Nunca se alarga un vencimiento por revocar antes de tiempo.
        if (hasta == null || ahora.isBefore(hasta)) {
            hasta = ahora;
        }
        actualizadoEn = ahora;
    }

    /**
     * Frena el rol sin cerrarlo: {@code SUSPENDIDO} deja de dar permisos y se puede deshacer.
     *
     * <p>Existe porque el estado está en el catálogo de docs/69 §4 y una suspensión de la persona
     * (docs/50 §3.2) tiene que poder congelar sus permisos sin destruir el rastro del rol.</p>
     */
    public void suspender(Instant ahora) {
        exigir(ahora, "La fecha de suspensión es obligatoria");
        if (estado.esTerminal()) {
            throw new TransicionInvalida("Un rol revocado ya no se suspende");
        }
        if (estado == EstadoRol.SUSPENDIDO) {
            return;
        }
        estado = EstadoRol.SUSPENDIDO;
        actualizadoEn = ahora;
    }

    /** Devuelve a {@code ACTIVO} un rol suspendido. Un revocado no vuelve (regla 7). */
    public void reactivar(Instant ahora) {
        exigir(ahora, "La fecha de reactivación es obligatoria");
        if (estado.esTerminal()) {
            throw new TransicionInvalida("Un rol revocado no se reactiva; se asigna otro");
        }
        if (estado == EstadoRol.ACTIVO) {
            return;
        }
        estado = EstadoRol.ACTIVO;
        actualizadoEn = ahora;
    }

    // ------------------------------------------------------------------
    // Consultas
    // ------------------------------------------------------------------

    /**
     * Dice si el rol <strong>concede permisos en este instante</strong>: tiene que estar {@code ACTIVO},
     * haber empezado y no haber vencido. Es la consulta que alimenta {@code puedeVender} y la que
     * responde «¿este encargado sigue siendo encargado hoy?».
     *
     * <p>Es una consulta y por eso no lanza. El borde de {@code hasta} es exclusivo: en el instante
     * exacto del vencimiento ya no hay permiso, igual que en la consulta del repositorio.</p>
     */
    public boolean estaVigente(Instant ahora) {
        exigir(ahora, "La fecha de consulta es obligatoria");
        if (!estado.concedePermisos()) {
            return false;
        }
        return !desde.isAfter(ahora) && (hasta == null || hasta.isAfter(ahora));
    }

    /** ¿Es del mismo rol y del mismo ámbito? Es la llave lógica de la regla 6. */
    public boolean chocaCon(AsignacionDeRol otra) {
        return otra != null
                && otra.estado.concedePermisos()
                && rol == otra.rol
                && Objects.equals(negocioId, otra.negocioId);
    }

    /**
     * Regla 6 (docs/69 §6): no se puede tener dos veces el mismo rol {@code ACTIVO} en el mismo ámbito.
     *
     * <p>Recibe lo que el repositorio encontró para esa persona porque el agregado no puede consultar
     * nada por su cuenta: el dominio no conoce la base. Lanza {@link RolYaAsignado} nombrando el rol,
     * que es lo único que hay que decirle a quien lo intentó.</p>
     */
    public void exigirQueNoChoqueCon(Collection<AsignacionDeRol> existentes) {
        if (existentes == null) {
            return;
        }
        for (AsignacionDeRol otra : existentes) {
            if (chocaCon(otra)) {
                throw new RolYaAsignado(
                        "Esa persona ya tiene el rol de %s en ese ámbito".formatted(rol.etiqueta()));
            }
        }
    }

    // ------------------------------------------------------------------
    // Accesores
    // ------------------------------------------------------------------

    public AsignacionDeRolId id() {
        return id;
    }

    public UsuarioId usuarioId() {
        return usuarioId;
    }

    /** Vacío cuando el rol no es de negocio (plataforma o global). */
    public Optional<UUID> negocioId() {
        return Optional.ofNullable(negocioId);
    }

    public Rol rol() {
        return rol;
    }

    public Ambito ambito() {
        return rol.ambito();
    }

    public EstadoRol estado() {
        return estado;
    }

    public Instant desde() {
        return desde;
    }

    /** Vacío = indefinido. */
    public Optional<Instant> hasta() {
        return Optional.ofNullable(hasta);
    }

    public Optional<UUID> asignadoPor() {
        return Optional.ofNullable(asignadoPor);
    }

    public Instant creadoEn() {
        return creadoEn;
    }

    public Instant actualizadoEn() {
        return actualizadoEn;
    }

    public long version() {
        return version;
    }

    /**
     * Anota la versión que la persistencia acaba de escribir. El agregado solo la transporta: quien
     * decide si hubo choque es la escritura condicionada del adaptador (docs/56 §10.1). No valida nada
     * ni es una regla de negocio.
     */
    public void anotarVersion(long version) {
        this.version = version;
    }

    // ------------------------------------------------------------------
    // Apoyo interno
    // ------------------------------------------------------------------

    /** Dato obligatorio ausente: error de dominio en español, nunca NullPointerException. */
    private static void exigir(Object valor, String mensaje) {
        if (valor == null) {
            throw new TransicionInvalida(mensaje);
        }
    }

    /** Regla 5: el ámbito del rol y la presencia de negocio dicen lo mismo. */
    private static void exigirAmbito(Rol rol, UUID negocioId) {
        if (rol.ambito().exigeNegocio() && negocioId == null) {
            throw new AmbitoInvalido(
                    "El rol de %s necesita un negocio".formatted(rol.etiqueta()));
        }
        if (!rol.ambito().exigeNegocio() && negocioId != null) {
            throw new AmbitoInvalido(
                    "El rol de %s no se ata a un negocio".formatted(rol.etiqueta()));
        }
    }

    /** Una vigencia que termina antes de empezar no es una vigencia (y la base la rechaza). */
    private static void exigirVigencia(Instant desde, Instant hasta) {
        if (hasta != null && !hasta.isAfter(desde)) {
            throw new RolInvalido("La vigencia del rol tiene que terminar después de empezar");
        }
    }

    /**
     * Lo guardado tiene que contar una historia coherente: un revocado trae fecha de fin, y un activo
     * con fin en el pasado no existe (eso se revoca, no se deja vencer en silencio).
     */
    private void exigirCoherenciaDeEstado() {
        if (estado.esTerminal() && hasta == null) {
            throw new RolInvalido("Un rol revocado tiene que traer la fecha en que dejó de valer");
        }
    }

    /** Sin datos personales: identifica la asignación y su rol, nada más. */
    @Override
    public String toString() {
        return "AsignacionDeRol[%s, %s/%s, %s]".formatted(id, rol.codigo(), rol.ambito().etiqueta(),
                estado.etiqueta());
    }
}
