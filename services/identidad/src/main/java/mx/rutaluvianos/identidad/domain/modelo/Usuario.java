package mx.rutaluvianos.identidad.domain.modelo;

import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.estado.NivelConfianza;
import mx.rutaluvianos.identidad.domain.instantanea.EstadoDelUsuario;
import mx.rutaluvianos.identidad.domain.politica.UmbralNivel;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Dinero;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.CalificacionInvalida;
import mx.rutaluvianos.identidad.domain.error.ContrasenaDebil;
import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;
import mx.rutaluvianos.identidad.domain.error.CredencialesInvalidas;
import mx.rutaluvianos.identidad.domain.error.CuentaBloqueada;
import mx.rutaluvianos.identidad.domain.error.FechaNacimientoInvalida;
import mx.rutaluvianos.identidad.domain.error.FechaNacimientoRequerida;
import mx.rutaluvianos.identidad.domain.error.HashInvalido;
import mx.rutaluvianos.identidad.domain.error.MontoInvalido;
import mx.rutaluvianos.identidad.domain.error.MotivoRequerido;
import mx.rutaluvianos.identidad.domain.error.NombreInvalido;
import mx.rutaluvianos.identidad.domain.error.TelefonoInvalido;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;
import mx.rutaluvianos.identidad.domain.error.UsuarioNoActivo;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.evento.CorreoVerificado;
import mx.rutaluvianos.identidad.domain.evento.TelefonoConfirmado;
import mx.rutaluvianos.identidad.domain.evento.UsuarioBloqueado;
import mx.rutaluvianos.identidad.domain.evento.UsuarioDadoDeBaja;
import mx.rutaluvianos.identidad.domain.evento.UsuarioRegistrado;
import mx.rutaluvianos.identidad.domain.evento.UsuarioSuspendido;

/**
 * Agregado raiz del servicio de identidad (docs/50 secciones 3 y 4).
 *
 * <p>Java puro: sin Spring, sin JPA, sin HTTP. El estado solo cambia por metodos con nombre de
 * negocio y cada uno respeta las invariantes de docs/50 seccion 3.3.</p>
 *
 * <p>La contrasena en claro nunca se guarda: el agregado solo conoce el hash que produce la
 * infraestructura ({@code ServicioHash}, Argon2id).</p>
 *
 * <p>Toda operacion que cambia el estado exige la fecha ({@link Instant}): el agregado no tiene
 * reloj propio, la hora la pone la aplicacion. No hay sobrecargas que la omitan.</p>
 */
public final class Usuario {

    /** Edad legal en Mexico para alcohol y tabaco (docs/50 seccion 3.2, caso CP-IDENT-016 de docs/casos/01). */
    private static final int EDAD_MINIMA_CATEGORIA_RESTRINGIDA = 18;

    /**
     * Control de dato imposible: una fecha de nacimiento de hace mas de 120 años no puede ser
     * real, asi que se rechaza en vez de adivinar la correcta (docs/50 secciones 3.2 y 8).
     */
    private static final int EDAD_MAXIMA_IMPOSIBLE = 120;

    /** Escala de la calificacion interna: 1 a 5 con maximo 2 decimales (docs/39 seccion 2, docs/09 seccion 13). */
    private static final BigDecimal CALIFICACION_MINIMA = BigDecimal.ONE;
    private static final BigDecimal CALIFICACION_MAXIMA = new BigDecimal("5");
    private static final int CALIFICACION_DECIMALES_MAXIMOS = 2;

    private final UsuarioId id;
    private NombrePersona nombre;
    private Correo correo;
    private Correo correoPendiente;
    private Instant correoPendienteVerificacionEn;
    private Telefono telefono;
    private String contrasenaHash;
    private Instant contrasenaActualizadaEn;
    private Instant correoVerificadoEn;
    private Instant telefonoVerificadoEn;
    private EstadoUsuario estado;
    private NivelConfianza nivelConfianza;
    private int pedidosEntregados;
    private Dinero montoCompradoTotal;
    private BigDecimal calificacionInterna;
    private LocalDate fechaNacimiento;
    private boolean aceptaMarketing;
    private final Instant creadoEn;
    private Instant actualizadoEn;
    private Instant bloqueadoEn;
    private String bloqueoMotivo;
    private Instant suspensionEn;
    private String suspensionMotivo;
    private Instant bajaEn;
    private String bajaMotivo;
    /** Contraseña que dejó el sistema (el comando del primer admin): solo sirve para cambiarse. */
    private boolean contrasenaTemporal;
    private Instant contrasenaTemporalVenceEn;
    private final List<Object> eventos = new ArrayList<>();

    private Usuario(UsuarioId id,
                    NombrePersona nombre,
                    Correo correo,
                    Telefono telefono,
                    String contrasenaHash,
                    LocalDate fechaNacimiento,
                    boolean aceptaMarketing,
                    Instant creadoEn) {
        this.id = id;
        this.nombre = nombre;
        this.correo = correo;
        this.telefono = telefono;
        this.contrasenaHash = contrasenaHash;
        this.fechaNacimiento = fechaNacimiento;
        this.aceptaMarketing = aceptaMarketing;
        this.creadoEn = creadoEn;
        this.actualizadoEn = creadoEn;
        this.estado = EstadoUsuario.PENDIENTE;
        this.nivelConfianza = NivelConfianza.NUEVO;
        this.pedidosEntregados = 0;
        this.montoCompradoTotal = Dinero.cero();
    }

    /**
     * Crea la cuenta en estado PENDIENTE y emite {@link UsuarioRegistrado}.
     *
     * @param contrasena     contrasena en claro, solo para validar (no se guarda)
     * @param contrasenaHash hash producido por infraestructura (Argon2id)
     */
    public static Usuario registrar(UsuarioId id,
                                    NombrePersona nombre,
                                    Correo correo,
                                    Telefono telefono,
                                    Contrasena contrasena,
                                    String contrasenaHash,
                                    LocalDate fechaNacimiento,
                                    boolean aceptaMarketing,
                                    Instant ahora) {
        exigir(id, "El identificador del usuario es obligatorio");
        if (nombre == null) {
            throw new NombreInvalido("Escribe tu nombre y apellidos");
        }
        if (correo == null) {
            throw new CorreoInvalido("Revisa tu correo");
        }
        if (telefono == null) {
            throw new TelefonoInvalido("El teléfono es obligatorio");
        }
        if (contrasena == null) {
            throw new ContrasenaDebil("La contraseña es obligatoria");
        }
        exigir(ahora, "La fecha de registro es obligatoria");

        contrasena.validarDistintaDe(correo, telefono);
        String hash = hashValido(contrasena, contrasenaHash);
        if (fechaNacimiento != null) {
            validarFechaNacimiento(fechaNacimiento, ahora);
        }

        Usuario usuario = new Usuario(id, nombre, correo, telefono, hash, fechaNacimiento, aceptaMarketing, ahora);
        usuario.eventos.add(new UsuarioRegistrado(id, correo, telefono, ahora));
        return usuario;
    }

    /**
     * Reconstruye un usuario <strong>desde la base de datos</strong> con todo su estado.
     *
     * <p>No emite eventos, pero si exige que lo guardado sea coherente: {@code ACTIVO} tiene que
     * traer las dos verificaciones; {@code BAJA} su fecha, su motivo y ningun correo pendiente;
     * {@code SUSPENDIDO} su fecha y su motivo, y ningun otro estado puede traerlos (decision 138).
     * {@code contrasenaHash} puede ser nulo: hay cuentas que solo entran con codigo por correo
     * (docs/39 seccion 2).</p>
     *
     * <p>Recibe un {@link EstadoDelUsuario} y no 25 parametros posicionales (decision 142,
     * docs/50 seccion 15): asi el orden de los datos no se puede intercambiar sin que el
     * compilador se queje. Las validaciones son las mismas de siempre.</p>
     *
     * <p>Sin este factory el repositorio tendria que usar reflexion.</p>
     */
    public static Usuario reconstruir(EstadoDelUsuario datos) {
        exigir(datos, "Los datos del usuario son obligatorios");
        String hash = datos.contrasenaHash() == null ? null : datos.contrasenaHash().trim();
        if (hash != null && hash.isEmpty()) {
            throw new HashInvalido("La contraseña debe guardarse cifrada");
        }
        exigirEstadoValido(datos.id(), datos.nombre(), datos.correo(), datos.telefono(), datos.estado(),
                datos.nivelConfianza(), datos.montoCompradoTotal(), datos.creadoEn(),
                datos.actualizadoEn(), datos.pedidosEntregados());
        exigirCoherenciaDeEstado(datos.estado(), datos.correoVerificadoEn(),
                datos.telefonoVerificadoEn(), datos.correoPendiente(), datos.bajaEn(),
                datos.bajaMotivo(), datos.suspensionEn(), datos.suspensionMotivo());

        Usuario usuario = new Usuario(datos.id(), datos.nombre(), datos.correo(), datos.telefono(), hash,
                datos.fechaNacimiento(), datos.aceptaMarketing(), datos.creadoEn());
        usuario.correoVerificadoEn = datos.correoVerificadoEn();
        usuario.telefonoVerificadoEn = datos.telefonoVerificadoEn();
        usuario.estado = datos.estado();
        usuario.nivelConfianza = datos.nivelConfianza();
        usuario.pedidosEntregados = datos.pedidosEntregados();
        usuario.montoCompradoTotal = datos.montoCompradoTotal();
        usuario.calificacionInterna = datos.calificacionInterna();
        usuario.actualizadoEn = datos.actualizadoEn();
        usuario.contrasenaActualizadaEn = datos.contrasenaActualizadaEn();
        usuario.correoPendiente = datos.correoPendiente();
        usuario.correoPendienteVerificacionEn = datos.correoPendienteVerificacionEn();
        usuario.bloqueadoEn = datos.bloqueadoEn();
        usuario.bloqueoMotivo = datos.bloqueoMotivo();
        usuario.suspensionEn = datos.suspensionEn();
        usuario.suspensionMotivo = datos.suspensionMotivo();
        usuario.bajaEn = datos.bajaEn();
        usuario.bajaMotivo = datos.bajaMotivo();
        if (datos.contrasenaTemporal() && datos.contrasenaTemporalVenceEn() == null) {
            throw new HashInvalido("Una contraseña temporal necesita su fecha de caducidad");
        }
        usuario.contrasenaTemporal = datos.contrasenaTemporal();
        usuario.contrasenaTemporalVenceEn = datos.contrasenaTemporalVenceEn();
        return usuario;
    }

    // ------------------------------------------------------------------
    // Verificacion y activacion
    // ------------------------------------------------------------------

    /** Marca el correo como verificado. Idempotente: si ya estaba, no falla ni repite evento. */
    public void verificarCorreo(Instant ahora) {
        exigir(ahora, "La fecha de verificación es obligatoria");
        exigirVigente("Una cuenta dada de baja no verifica correos");
        if (correoVerificadoEn != null) {
            return;
        }
        correoVerificadoEn = ahora;
        actualizadoEn = ahora;
        eventos.add(new CorreoVerificado(id, correo, ahora));
    }

    /** Marca el telefono como confirmado por SMS. Idempotente. */
    public void confirmarTelefono(Instant ahora) {
        exigir(ahora, "La fecha de confirmación es obligatoria");
        exigirVigente("Una cuenta dada de baja no confirma teléfonos");
        if (telefonoVerificadoEn != null) {
            return;
        }
        telefonoVerificadoEn = ahora;
        actualizadoEn = ahora;
        eventos.add(new TelefonoConfirmado(id, telefono, ahora));
    }

    /** Pasa de PENDIENTE a ACTIVO; exige correo y telefono verificados (invariante 3). */
    public void activar(Instant ahora) {
        exigir(ahora, "La fecha de activación es obligatoria");
        if (estado == EstadoUsuario.ACTIVO) {
            return;
        }
        if (estado == EstadoUsuario.SUSPENDIDO) {
            throw new TransicionInvalida("La cuenta está suspendida; usa reactivar");
        }
        if (estado == EstadoUsuario.BLOQUEADO) {
            throw new TransicionInvalida("La cuenta está bloqueada y no se puede activar");
        }
        if (estado == EstadoUsuario.BAJA) {
            throw new TransicionInvalida("La cuenta está dada de baja y no se puede activar");
        }
        if (!estaCorreoVerificado() || !estaTelefonoConfirmado()) {
            throw new UsuarioNoActivo("Confirma tu correo y teléfono para continuar");
        }
        estado = EstadoUsuario.ACTIVO;
        actualizadoEn = ahora;
    }

    // ------------------------------------------------------------------
    // Permisos (consultas, no lanzan)
    // ------------------------------------------------------------------

    /**
     * Dice si el estado deja entrar a la app: {@code PENDIENTE}, {@code ACTIVO} y
     * {@code SUSPENDIDO} sí; {@code BLOQUEADO} y {@code BAJA} no (docs/50 seccion 3.2 y
     * docs/55 seccion 5).
     *
     * <p>Es una consulta y por eso no lanza. Para que el caso de uso no tenga que conocer los
     * estados, la regla que decide el error vive en {@link #exigirEntradaPermitida()}.</p>
     */
    public boolean puedeEntrar() {
        return estado.permiteInicioSesion();
    }

    /**
     * Exige que la cuenta pueda entrar (decision 137, docs/50 seccion 13). La regla vive aqui y no
     * en el caso de uso: {@code BLOQUEADO} se anuncia con {@link CuentaBloqueada} porque la persona
     * ya demostro la contrasena; {@code BAJA} responde {@code CredencialesInvalidas} para no revelar
     * que la cuenta existe (docs/55 seccion 5).
     */
    public void exigirEntradaPermitida() {
        if (puedeEntrar()) {
            return;
        }
        if (estado == EstadoUsuario.BLOQUEADO) {
            throw new CuentaBloqueada(CuentaBloqueada.MENSAJE);
        }
        throw new CredencialesInvalidas();
    }

    /**
     * Exige que la cuenta pueda verificar su correo o su telefono (CU-02 y CU-03 de docs/54 §3).
     *
     * <p>{@code PENDIENTE}, {@code ACTIVO} y {@code SUSPENDIDO} si; {@code BLOQUEADO} y
     * {@code BAJA} no. Una cuenta bloqueada no puede seguir reuniendo verificaciones para
     * reabrirse sola, y una dada de baja ya no verifica nada. La regla vive aqui para que el caso
     * de uso no tenga que conocer los estados; el error sale como {@link UsuarioNoActivo}
     * (403 {@code CUENTA_BLOQUEADA}, docs/59 §2).</p>
     */
    public void exigirVerificacionPermitida() {
        if (!puedeRecibirCodigo()) {
            throw new UsuarioNoActivo(UsuarioNoActivo.MENSAJE_VERIFICACION);
        }
    }

    /**
     * Nombre historico de {@link #puedeEntrar()}, conservado para las consultas de perfil. Desde la
     * decision 137 tambien devuelve {@code true} para {@code PENDIENTE}, porque docs/55 seccion 5
     * deja entrar a la app para mostrar "verifica tu correo".
     */
    public boolean puedeIniciarSesion() {
        return puedeEntrar();
    }

    /**
     * Dice si la cuenta puede recibir un codigo nuevo: {@code PENDIENTE}, {@code ACTIVO} y
     * {@code SUSPENDIDO} si; {@code BLOQUEADO} y {@code BAJA} no (decision 141, docs/54 seccion
     * 6.9.9).
     *
     * <p>Es una consulta y por eso no lanza. Para que {@code SolicitarCodigo} no tenga que conocer
     * los estados, la regla vive aqui: el caso de uso solo pregunta y, pase lo que pase, responde
     * lo mismo (decision 136).</p>
     */
    public boolean puedeRecibirCodigo() {
        return estado.permiteRecibirCodigo();
    }

    /** Exige ACTIVO y correo y telefono verificados (docs/50 seccion 3.2). */
    public boolean puedeComprar() {
        return estado.permiteOperar() && estaCorreoVerificado() && estaTelefonoConfirmado();
    }

    /**
     * Ademas de poder comprar, el usuario tiene que operar un negocio aprobado; ese rol lo
     * verifica el caso de uso y llega por parametro (docs/50 seccion 3.2).
     */
    public boolean puedeVender(boolean tieneRolDeNegocioAprobado) {
        return tieneRolDeNegocioAprobado && puedeComprar();
    }

    /**
     * Categoria restringida (alcohol/tabaco, CP-IDENT-016): exige fecha de nacimiento y mayoria
     * de edad. Si falta la fecha se lanza {@link FechaNacimientoRequerida} para que la app la pida;
     * el bloqueo es de la compra, nunca de la cuenta.
     */
    public boolean puedeComprarCategoriaRestringida(LocalDate hoy) {
        exigir(hoy, "La fecha de hoy es obligatoria");
        if (!puedeComprar()) {
            return false;
        }
        if (fechaNacimiento == null) {
            throw new FechaNacimientoRequerida("Necesitamos tu fecha de nacimiento para esta compra");
        }
        return Period.between(fechaNacimiento, hoy).getYears() >= EDAD_MINIMA_CATEGORIA_RESTRINGIDA;
    }

    // ------------------------------------------------------------------
    // Cambios de estado
    // ------------------------------------------------------------------

    /** Suspende la cuenta con motivo obligatorio y guarda fecha y motivo (decision 138). */
    public void suspender(String motivo, Instant ahora) {
        exigirMotivo(motivo);
        exigir(ahora, "La fecha de suspensión es obligatoria");
        if (estado == EstadoUsuario.BLOQUEADO) {
            throw new TransicionInvalida("Una cuenta bloqueada no se suspende");
        }
        if (!estado.puedeTransicionarA(EstadoUsuario.SUSPENDIDO)) {
            throw new TransicionInvalida("No se puede suspender una cuenta en estado " + estado.etiqueta());
        }
        String motivoLimpio = motivo.trim();
        estado = EstadoUsuario.SUSPENDIDO;
        suspensionEn = ahora;
        suspensionMotivo = motivoLimpio;
        actualizadoEn = ahora;
        eventos.add(new UsuarioSuspendido(id, motivoLimpio, ahora));
    }

    /** Vuelve a ACTIVO. Solo desde SUSPENDIDO, y borra la fecha y el motivo de la suspension. */
    public void reactivar(Instant ahora) {
        exigir(ahora, "La fecha de reactivación es obligatoria");
        if (estado != EstadoUsuario.SUSPENDIDO) {
            throw new TransicionInvalida(mensajeParaReactivar());
        }
        if (!estaCorreoVerificado() || !estaTelefonoConfirmado()) {
            throw new UsuarioNoActivo("Confirma tu correo y teléfono para continuar");
        }
        estado = EstadoUsuario.ACTIVO;
        suspensionEn = null;
        suspensionMotivo = null;
        actualizadoEn = ahora;
    }

    /**
     * Bloqueo administrativo: guarda fecha y motivo y emite el evento {@link UsuarioBloqueado} para
     * que quede rastro de auditoria. El rol de admin lo valida el caso de uso. La excepcion
     * {@link CuentaBloqueada} no se lanza aqui: la usa el login (docs/50 seccion 8).
     */
    public void bloquear(String motivo, Instant ahora) {
        exigirMotivo(motivo);
        exigir(ahora, "La fecha del bloqueo es obligatoria");
        if (estado == EstadoUsuario.BLOQUEADO) {
            throw new TransicionInvalida("La cuenta ya está bloqueada");
        }
        if (!estado.puedeTransicionarA(EstadoUsuario.BLOQUEADO)) {
            throw new TransicionInvalida("No se puede bloquear una cuenta en estado " + estado.etiqueta());
        }
        String motivoLimpio = motivo.trim();
        estado = EstadoUsuario.BLOQUEADO;
        bloqueadoEn = ahora;
        bloqueoMotivo = motivoLimpio;
        suspensionEn = null;
        suspensionMotivo = null;
        actualizadoEn = ahora;
        eventos.add(new UsuarioBloqueado(id, motivoLimpio, ahora));
    }

    /**
     * Baja definitiva: estado BAJA (terminal), motivo registrado y anonimizacion de nombre y
     * telefono. Emite el evento {@link UsuarioDadoDeBaja}.
     *
     * <p>Quien puede darse de baja lo dice {@link EstadoUsuario#puedeTransicionarA}: voluntaria
     * desde ACTIVO, SUSPENDIDO y PENDIENTE; desde BLOQUEADO solo la ejecuta el admin
     * (docs/50 secciones 4 y 12, docs/39 seccion 3). El rol de admin lo valida el caso de uso.</p>
     */
    public void darDeBaja(String motivo, Instant ahora) {
        exigirMotivo(motivo);
        exigir(ahora, "La fecha de baja es obligatoria");
        if (!estado.puedeTransicionarA(EstadoUsuario.BAJA)) {
            throw new TransicionInvalida("La cuenta ya está dada de baja");
        }
        String motivoLimpio = motivo.trim();
        estado = EstadoUsuario.BAJA;
        bajaEn = ahora;
        bajaMotivo = motivoLimpio;
        suspensionEn = null;
        suspensionMotivo = null;
        actualizadoEn = ahora;
        nombre = NombrePersona.anonimizado();
        telefono = Telefono.anonimizado();
        correoPendiente = null;
        correoPendienteVerificacionEn = null;
        eventos.add(new UsuarioDadoDeBaja(id, motivoLimpio, ahora));
    }

    // ------------------------------------------------------------------
    // Credenciales y correo
    // ------------------------------------------------------------------

    /** Guarda el hash nuevo y registra cuando se cambio. La fecha es obligatoria. */
    public void cambiarContrasena(String nuevoHash, Instant ahora) {
        exigir(ahora, "La fecha del cambio de contraseña es obligatoria");
        exigirVigente("Una cuenta dada de baja no cambia su contraseña");
        String hash = nuevoHash == null ? "" : nuevoHash.trim();
        if (hash.isEmpty()) {
            throw new HashInvalido("La contraseña debe guardarse cifrada");
        }
        if (hash.equals(contrasenaHash)) {
            throw new HashInvalido("La contraseña nueva debe ser distinta a la anterior");
        }
        contrasenaHash = hash;
        contrasenaActualizadaEn = ahora;
        actualizadoEn = ahora;
        // Una contraseña elegida por la persona ya no es la temporal: la marca se apaga siempre
        // (cambio con sesión, restablecimiento o cambio forzoso), nunca queda una temporal viva.
        contrasenaTemporal = false;
        contrasenaTemporalVenceEn = null;
    }

    /**
     * Marca la contraseña actual como <strong>temporal</strong>: la dejó el sistema (decisión 270) y
     * solo sirve para entrar a cambiarla, hasta {@code venceEn}. Después de esa fecha ya no sirve ni
     * para eso: la persona recupera la cuenta con el código de recuperación.
     */
    public void marcarContrasenaTemporal(Instant venceEn, Instant ahora) {
        exigir(venceEn, "La caducidad de la contraseña temporal es obligatoria");
        exigir(ahora, "La fecha de la marca es obligatoria");
        if (!venceEn.isAfter(ahora)) {
            throw new HashInvalido("La contraseña temporal tiene que vencer en el futuro");
        }
        contrasenaTemporal = true;
        contrasenaTemporalVenceEn = venceEn;
        actualizadoEn = ahora;
    }

    /** {@code true} si la contraseña actual es la temporal, esté vigente o ya caducada. */
    public boolean tieneContrasenaTemporal() {
        return contrasenaTemporal;
    }

    /** La temporal sirve solo antes de su caducidad (el instante exacto de caducar ya no sirve). */
    public boolean contrasenaTemporalVigente(Instant ahora) {
        exigir(ahora, "La fecha de consulta es obligatoria");
        return contrasenaTemporal && contrasenaTemporalVenceEn != null
                && ahora.isBefore(contrasenaTemporalVenceEn);
    }

    /** {@code true} si la contraseña es temporal y ya caducó: no sirve para nada. */
    public boolean contrasenaTemporalVencida(Instant ahora) {
        return contrasenaTemporal && !contrasenaTemporalVigente(ahora);
    }

    public Optional<Instant> contrasenaTemporalVenceEn() {
        return Optional.ofNullable(contrasenaTemporalVenceEn);
    }

    /**
     * Deja un correo pendiente de confirmar y guarda cuando se pidió el cambio
     * ({@code correoPendienteVerificacionEn}, docs/50 seccion 3.2). El correo del usuario
     * <strong>no</strong> cambia hasta que se confirme el nuevo (invariante 2).
     */
    public void solicitarCambioCorreo(Correo nuevo, Instant ahora) {
        exigir(nuevo, "El correo nuevo es obligatorio");
        exigir(ahora, "La fecha de la solicitud es obligatoria");
        exigirVigente("Una cuenta dada de baja no cambia su correo");
        if (nuevo.mismoQue(correo)) {
            throw new CorreoInvalido("El correo nuevo debe ser distinto al actual");
        }
        correoPendiente = nuevo;
        correoPendienteVerificacionEn = ahora;
    }

    /** Aplica el correo pendiente (ya verificado) y emite {@link CorreoVerificado}. */
    public void confirmarCambioCorreo(Instant ahora) {
        exigir(ahora, "La fecha de confirmación es obligatoria");
        exigirVigente("Una cuenta dada de baja no cambia su correo");
        if (correoPendiente == null) {
            throw new TransicionInvalida("No hay un correo pendiente de confirmar");
        }
        correo = correoPendiente;
        correoPendiente = null;
        correoPendienteVerificacionEn = null;
        correoVerificadoEn = ahora;
        actualizadoEn = ahora;
        eventos.add(new CorreoVerificado(id, correo, ahora));
    }

    // ------------------------------------------------------------------
    // Actividad, nivel de confianza y edad
    // ------------------------------------------------------------------

    /**
     * Suma un pedido entregado, su monto <strong>y recalcula el nivel</strong> con los umbrales
     * configurados. El monto total nunca disminuye (invariante 5); el nivel solo sube
     * (invariante 6).
     */
    public void registrarPedidoEntregado(Dinero monto, Instant ahora, Map<NivelConfianza, UmbralNivel> umbrales) {
        exigir(monto, "El monto del pedido es obligatorio");
        exigir(ahora, "La fecha del pedido es obligatoria");
        exigir(umbrales, "Los umbrales de nivel son obligatorios");
        exigirVigente("Una cuenta dada de baja no registra pedidos");
        if (!monto.esPositivo()) {
            throw new MontoInvalido("El monto del pedido debe ser mayor a cero");
        }
        pedidosEntregados = pedidosEntregados + 1;
        montoCompradoTotal = montoCompradoTotal.sumar(monto);
        nivelConfianza = calcularNivelConfianza(umbrales, ahora);
        actualizadoEn = ahora;
    }

    /**
     * Nivel que le corresponde hoy segun los umbrales recibidos (nunca menor al ya alcanzado:
     * bajarlo exige un incidente auditado, fuera de docs/50 seccion 3.2).
     */
    public NivelConfianza calcularNivelConfianza(Map<NivelConfianza, UmbralNivel> umbrales, Instant ahora) {
        exigir(umbrales, "Los umbrales de nivel son obligatorios");
        exigir(ahora, "La fecha de cálculo es obligatoria");
        long dias = Math.max(0, ChronoUnit.DAYS.between(creadoEn, ahora));
        NivelConfianza calculado = NivelConfianza.evaluar(montoCompradoTotal, pedidosEntregados, dias, umbrales);
        return calculado.esMayorOIgualA(nivelConfianza) ? calculado : nivelConfianza;
    }

    /**
     * Guarda la fecha de nacimiento cuando la app la pide al comprar alcohol o tabaco
     * (docs/50 seccion 3.2). Solo se registra una vez: cambiarla es otro caso de uso.
     */
    public void registrarFechaNacimiento(LocalDate fecha, Instant ahora) {
        exigir(ahora, "La fecha del registro es obligatoria");
        exigirVigente("Una cuenta dada de baja no registra su fecha de nacimiento");
        if (fecha == null) {
            throw new FechaNacimientoInvalida("Revisa tu fecha de nacimiento");
        }
        if (fechaNacimiento != null) {
            throw new FechaNacimientoInvalida("La fecha de nacimiento ya está registrada");
        }
        validarFechaNacimiento(fecha, ahora);
        fechaNacimiento = fecha;
        actualizadoEn = ahora;
    }

    /**
     * Promedio interno de calificaciones: 1 a 5 con maximo 2 decimales, igual que
     * {@code numeric(3,2)} en la base (docs/39 seccion 2 y docs/50 seccion 3.2). Nunca redondea:
     * un valor con mas decimales es un error de quien lo calculo. Solo lo escribe el sistema.
     */
    public void actualizarCalificacion(BigDecimal calificacion, Instant ahora) {
        exigir(calificacion, "La calificación es obligatoria");
        exigir(ahora, "La fecha de la calificación es obligatoria");
        exigirVigente("Una cuenta dada de baja no se califica");
        if (calificacion.compareTo(CALIFICACION_MINIMA) < 0
                || calificacion.compareTo(CALIFICACION_MAXIMA) > 0) {
            throw new CalificacionInvalida("La calificación debe estar entre 1 y 5");
        }
        if (calificacion.scale() > CALIFICACION_DECIMALES_MAXIMOS) {
            throw new CalificacionInvalida("La calificación admite como máximo dos decimales");
        }
        this.calificacionInterna = calificacion;
        actualizadoEn = ahora;
    }

    // ------------------------------------------------------------------
    // Eventos de dominio
    // ------------------------------------------------------------------

    /** Devuelve y vacia los eventos pendientes de publicar (outbox, docs/50 seccion 6). */
    public List<Object> tomarEventos() {
        List<Object> pendientes = List.copyOf(eventos);
        eventos.clear();
        return pendientes;
    }

    /** Solo lectura, sin vaciar la lista. */
    public List<Object> eventosPendientes() {
        return List.copyOf(eventos);
    }

    // ------------------------------------------------------------------
    // Consultas de estado
    // ------------------------------------------------------------------

    public boolean estaCorreoVerificado() {
        return correoVerificadoEn != null;
    }

    public boolean estaTelefonoConfirmado() {
        return telefonoVerificadoEn != null;
    }

    public UsuarioId id() {
        return id;
    }

    public NombrePersona nombre() {
        return nombre;
    }

    public Correo correo() {
        return correo;
    }

    public Optional<Correo> correoPendiente() {
        return Optional.ofNullable(correoPendiente);
    }

    public Optional<Instant> correoPendienteVerificacionEn() {
        return Optional.ofNullable(correoPendienteVerificacionEn);
    }

    public Telefono telefono() {
        return telefono;
    }

    public String contrasenaHash() {
        return contrasenaHash;
    }

    public Optional<Instant> contrasenaActualizadaEn() {
        return Optional.ofNullable(contrasenaActualizadaEn);
    }

    public Optional<Instant> correoVerificadoEn() {
        return Optional.ofNullable(correoVerificadoEn);
    }

    public Optional<Instant> telefonoVerificadoEn() {
        return Optional.ofNullable(telefonoVerificadoEn);
    }

    public EstadoUsuario estado() {
        return estado;
    }

    public NivelConfianza nivelConfianza() {
        return nivelConfianza;
    }

    public int pedidosEntregados() {
        return pedidosEntregados;
    }

    public Dinero montoCompradoTotal() {
        return montoCompradoTotal;
    }

    public Optional<BigDecimal> calificacionInterna() {
        return Optional.ofNullable(calificacionInterna);
    }

    public Optional<LocalDate> fechaNacimiento() {
        return Optional.ofNullable(fechaNacimiento);
    }

    public boolean aceptaMarketing() {
        return aceptaMarketing;
    }

    public Instant creadoEn() {
        return creadoEn;
    }

    public Instant actualizadoEn() {
        return actualizadoEn;
    }

    public Optional<Instant> bloqueadoEn() {
        return Optional.ofNullable(bloqueadoEn);
    }

    public Optional<String> bloqueoMotivo() {
        return Optional.ofNullable(bloqueoMotivo);
    }

    /** Cuando se suspendio la cuenta; vacio si no esta suspendida (decision 138). */
    public Optional<Instant> suspensionEn() {
        return Optional.ofNullable(suspensionEn);
    }

    /** Por que se suspendio la cuenta, para que la persona lo sepa (decision 138). */
    public Optional<String> suspensionMotivo() {
        return Optional.ofNullable(suspensionMotivo);
    }

    public Optional<Instant> bajaEn() {
        return Optional.ofNullable(bajaEn);
    }

    public Optional<String> bajaMotivo() {
        return Optional.ofNullable(bajaMotivo);
    }

    // ------------------------------------------------------------------
    // Apoyo interno
    // ------------------------------------------------------------------

    /** Dato obligatorio ausente: error de dominio en espanol, nunca NullPointerException. */
    private static void exigir(Object valor, String mensaje) {
        if (valor == null) {
            throw new TransicionInvalida(mensaje);
        }
    }

    /** Valida el hash que llega del adaptador (Argon2id) y lo devuelve limpio. */
    private static String hashValido(Contrasena contrasena, String contrasenaHash) {
        String hash = contrasenaHash == null ? "" : contrasenaHash.trim();
        if (hash.isEmpty() || contrasena.esIgualA(hash)) {
            throw new HashInvalido("La contraseña debe guardarse cifrada");
        }
        return hash;
    }

    /** Todo lo que la base tiene que traer para poder reconstruir al usuario. */
    private static void exigirEstadoValido(UsuarioId id, NombrePersona nombre, Correo correo,
                                         Telefono telefono, EstadoUsuario estado,
                                         NivelConfianza nivelConfianza, Dinero montoCompradoTotal,
                                         Instant creadoEn, Instant actualizadoEn, int pedidosEntregados) {
        exigir(id, "El identificador del usuario es obligatorio");
        exigir(nombre, "El nombre del usuario es obligatorio");
        exigir(correo, "El correo del usuario es obligatorio");
        exigir(telefono, "El teléfono del usuario es obligatorio");
        exigir(estado, "El estado del usuario es obligatorio");
        exigir(nivelConfianza, "El nivel de confianza es obligatorio");
        exigir(montoCompradoTotal, "El monto comprado es obligatorio");
        exigir(creadoEn, "La fecha de creación es obligatoria");
        exigir(actualizadoEn, "La fecha de actualización es obligatoria");
        if (pedidosEntregados < 0) {
            throw new IllegalArgumentException("Los pedidos entregados no pueden ser negativos");
        }
    }

    /**
     * Invariantes que la fila guardada tiene que cumplir (docs/50 seccion 3.2): si el estado no
     * cuadra con sus fechas, la base trae un dato corrupto y es error de programacion.
     */
    private static void exigirCoherenciaDeEstado(EstadoUsuario estado,
                                                 Instant correoVerificadoEn,
                                                 Instant telefonoVerificadoEn,
                                                 Correo correoPendiente,
                                                 Instant bajaEn,
                                                 String bajaMotivo,
                                                 Instant suspensionEn,
                                                 String suspensionMotivo) {
        if (estado == EstadoUsuario.ACTIVO
                && (correoVerificadoEn == null || telefonoVerificadoEn == null)) {
            throw new TransicionInvalida(
                    "Un usuario ACTIVO tiene que traer correo y teléfono verificados");
        }
        exigirCoherenciaDeSuspension(estado, suspensionEn, suspensionMotivo);
        if (estado != EstadoUsuario.BAJA) {
            return;
        }
        if (bajaEn == null) {
            throw new TransicionInvalida("Un usuario dado de baja tiene que traer la fecha de baja");
        }
        if (bajaMotivo == null || bajaMotivo.isBlank()) {
            throw new TransicionInvalida("Un usuario dado de baja tiene que traer el motivo");
        }
        if (correoPendiente != null) {
            throw new TransicionInvalida("Un usuario dado de baja no puede tener correo pendiente");
        }
    }

    /**
     * La suspension y sus datos van juntos (decision 138): solo un SUSPENDIDO tiene fecha y motivo,
     * y los dos son obligatorios. Cualquier otra combinacion es una fila corrupta.
     */
    private static void exigirCoherenciaDeSuspension(EstadoUsuario estado,
                                                     Instant suspensionEn,
                                                     String suspensionMotivo) {
        boolean hayMotivo = suspensionMotivo != null && !suspensionMotivo.isBlank();
        if (estado != EstadoUsuario.SUSPENDIDO) {
            if (suspensionEn != null || hayMotivo) {
                throw new TransicionInvalida(
                        "Solo una cuenta suspendida tiene fecha y motivo de suspensión");
            }
            return;
        }
        if (suspensionEn == null) {
            throw new TransicionInvalida(
                    "Un usuario SUSPENDIDO tiene que traer la fecha de suspensión");
        }
        if (!hayMotivo) {
            throw new TransicionInvalida(
                    "Un usuario SUSPENDIDO tiene que traer el motivo de la suspensión");
        }
    }

    private static void exigirMotivo(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new MotivoRequerido("Escribe el motivo");
        }
    }

    /**
     * Rechaza fechas imposibles: futura o de hace mas de 120 años. El limite de 120 años es solo
     * un control de dato mal capturado (docs/50 secciones 3.2 y 8), no una regla de negocio.
     */
    private static void validarFechaNacimiento(LocalDate fecha, Instant ahora) {
        LocalDate hoy = LocalDate.ofInstant(Objects.requireNonNull(ahora), ZoneOffset.UTC);
        if (fecha.isAfter(hoy)) {
            throw new FechaNacimientoInvalida("La fecha de nacimiento no puede estar en el futuro");
        }
        if (fecha.isBefore(hoy.minusYears(EDAD_MAXIMA_IMPOSIBLE))) {
            throw new FechaNacimientoInvalida("Revisa tu fecha de nacimiento");
        }
    }

    private void exigirVigente(String mensaje) {
        if (estado == EstadoUsuario.BAJA) {
            throw new TransicionInvalida(mensaje);
        }
    }

    /** Mensaje de reactivacion segun el estado real: no dice "usa reactivar" cuando no aplica. */
    private String mensajeParaReactivar() {
        return switch (estado) {
            case ACTIVO -> "La cuenta ya está activa";
            case BLOQUEADO -> "La cuenta está bloqueada y no se reactiva";
            case BAJA -> "La cuenta está dada de baja y no se reactiva";
            case PENDIENTE -> "La cuenta está pendiente de verificación; usa activar";
            case SUSPENDIDO -> "La cuenta está suspendida; usa reactivar";
        };
    }

    /** Nunca incluye correo, telefono ni nombre: los logs no llevan datos personales. */
    @Override
    public String toString() {
        return "Usuario[" + id + ", " + estado.etiqueta() + "]";
    }
}
