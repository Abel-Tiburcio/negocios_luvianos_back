package mx.rutaluvianos.identidad.application.caso;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.OrigenDelComando;
import mx.rutaluvianos.identidad.application.dto.PrimerAdminCreado;
import mx.rutaluvianos.identidad.application.dto.SolicitudDePrimerAdmin;
import mx.rutaluvianos.identidad.application.port.entrada.CrearPrimerAdmin;
import mx.rutaluvianos.identidad.application.port.salida.ControlDelPrimerAdmin;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeContrasenaTemporal;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorId;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.domain.error.CorreoDeAdminYaEnUso;
import mx.rutaluvianos.identidad.domain.error.ErrorDominio;
import mx.rutaluvianos.identidad.domain.error.PrimerAdminYaExiste;
import mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado;
import mx.rutaluvianos.identidad.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Crea al primer admin (decisiones 135 y 259, docs/52 §2, docs/83 A1 a A5, A9 y A10).
 *
 * <p><strong>Todo en una transaccion con su auditoria</strong> ({@link OperacionAuditada}, decision
 * 254): la cuenta, su rol y la fila «primer admin creado» se confirman juntas o no queda nada. Si la
 * auditoria falla, la cuenta se deshace.</p>
 *
 * <p><strong>Orden dentro de la transaccion</strong> (el orden importa por la carrera de A4):</p>
 * <ol>
 *   <li>Se validan los datos con los objetos de valor del registro normal (nombre, correo, telefono).</li>
 *   <li>Se toma el candado exclusivo del primer admin: una corrida simultanea espera aqui.</li>
 *   <li>Con el candado ya tomado, se comprueba que no haya admin (A3) y que el correo y el telefono no
 *       pertenezcan a ninguna cuenta (A5, decision 259). El comando <strong>nunca convierte</strong>
 *       una cuenta existente en admin.</li>
 *   <li>Se crea el usuario por la misma fabrica del registro ({@link Usuario#registrar}), se marcan
 *       correo y telefono como verificados (los tecleo el operador en el servidor) y se activa.</li>
 *   <li>Se da el rol {@code admin}. El segundo paso no se marca aqui: lo exige el cambio S a todo
 *       rol de plataforma, asi que el primer inicio de sesion devuelve el desafio {@code CONFIGURAR}.</li>
 * </ol>
 *
 * <p><strong>La contraseña temporal</strong> se genera aqui, se guarda solo su hash (Argon2id) y viaja
 * en claro unicamente en el resultado, para mostrarse una vez. Nunca entra a la auditoria, a un log ni
 * a un mensaje de error.</p>
 *
 * <p><strong>Cierra el caso A7 (docs/83, decisión 270):</strong> la cuenta nace con la marca de
 * contraseña temporal. El primer inicio de sesión no da acceso ni desafío del segundo paso: da un acceso
 * intermedio que solo sirve para cambiarla ({@code POST /v1/sesiones/cambio-contrasena}). Si pasan los
 * días configurados sin cambiarla, caduca y la cuenta se recupera por el camino de recuperación.</p>
 */
public final class ServicioCrearPrimerAdmin implements CrearPrimerAdmin {

    static final String ACCION = "CREAR_PRIMER_ADMIN";
    static final String ENTIDAD = "usuario";

    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final ControlDelPrimerAdmin control;
    private final ServicioHash servicioHash;
    private final GeneradorDeContrasenaTemporal generadorDeContrasena;
    private final GeneradorId generadorId;
    private final Reloj reloj;
    private final OperacionAuditada auditada;
    private final Duration vigenciaDeLaTemporal;

    /**
     * @param vigenciaDeLaTemporal cuánto sirve la contraseña temporal (7 días por defecto, decisión 270);
     *                             viene de la configuración
     */
    public ServicioCrearPrimerAdmin(RepositorioUsuarios usuarios, RepositorioRoles roles,
            ControlDelPrimerAdmin control, ServicioHash servicioHash,
            GeneradorDeContrasenaTemporal generadorDeContrasena, GeneradorId generadorId, Reloj reloj,
            OperacionAuditada auditada, Duration vigenciaDeLaTemporal) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.control = Objects.requireNonNull(control, "El control del primer admin es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.generadorDeContrasena = Objects.requireNonNull(generadorDeContrasena,
                "El generador de contraseña temporal es obligatorio");
        this.generadorId = Objects.requireNonNull(generadorId, "El generador de id es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.auditada = Objects.requireNonNull(auditada, "La operación auditada es obligatoria");
        Objects.requireNonNull(vigenciaDeLaTemporal, "La vigencia de la contraseña temporal es obligatoria");
        if (vigenciaDeLaTemporal.isZero() || vigenciaDeLaTemporal.isNegative()) {
            throw new IllegalArgumentException(
                    "La vigencia de la contraseña temporal tiene que ser mayor que cero: %s"
                            .formatted(vigenciaDeLaTemporal));
        }
        this.vigenciaDeLaTemporal = vigenciaDeLaTemporal;
    }

    @Override
    public PrimerAdminCreado ejecutar(SolicitudDePrimerAdmin solicitud, OrigenDelComando origen) {
        Objects.requireNonNull(solicitud, "La solicitud del primer admin es obligatoria");
        Objects.requireNonNull(origen, "El origen del comando es obligatorio");
        Instant ahora = reloj.ahora();

        return auditada.ejecutar(
                () -> crear(solicitud, ahora),
                creado -> eventoDeExito(creado, origen, ahora),
                rechazo -> eventoDeRechazo(rechazo, solicitud, origen, ahora));
    }

    private PrimerAdminCreado crear(SolicitudDePrimerAdmin solicitud, Instant ahora) {
        // 1. Las mismas reglas del registro normal: si algo viene mal, el dominio se detiene aqui.
        NombrePersona nombre = new NombrePersona(solicitud.nombre(), solicitud.apellidos());
        Correo correo = new Correo(solicitud.correo());
        Telefono telefono = new Telefono(solicitud.telefono());

        // 2. Candado: dos corridas al mismo tiempo se ponen en fila (A4).
        control.tomarCandado();

        // 3. Con el candado tomado, ya nadie puede crear un admin entre esta pregunta y el guardado.
        if (control.existeAdmin()) {
            throw new PrimerAdminYaExiste();
        }
        if (usuarios.existeCorreo(correo)) {
            throw new CorreoDeAdminYaEnUso();
        }
        if (usuarios.existeTelefono(telefono)) {
            throw new TelefonoYaRegistrado("Ese teléfono ya tiene una cuenta; usa otro");
        }

        // 4. Contraseña temporal: en claro solo aqui y en el resultado; a la base va el hash.
        String contrasenaTemporal = generadorDeContrasena.generar();
        UsuarioId id = generadorId.generar();
        Usuario admin = Usuario.registrar(id, nombre, correo, telefono, new Contrasena(contrasenaTemporal),
                servicioHash.hash(contrasenaTemporal), null, false, ahora);
        // Los tecleo el operador en el servidor: no hay a quien mandarle un codigo (docs/83 A1).
        admin.verificarCorreo(ahora);
        admin.confirmarTelefono(ahora);
        admin.activar(ahora);
        // La contraseña que se muestra en la terminal es temporal (decisión 270, docs/83 A7): solo sirve
        // para entrar a cambiarla y caduca. Se marca ANTES de guardar: una cuenta sin marca no existe.
        admin.marcarContrasenaTemporal(ahora.plus(vigenciaDeLaTemporal), ahora);
        usuarios.guardar(admin);

        // 5. El rol. asignadoPor = null: lo da el sistema, no una persona.
        roles.guardar(AsignacionDeRol.asignar(AsignacionDeRolId.generar(), id, null, Rol.ADMIN, null,
                ahora, null));
        return new PrimerAdminCreado(id, correo, contrasenaTemporal);
    }

    /** «Primer admin creado»: quien lo corrio y desde donde, sin contraseña ni datos de mas (A9). */
    private static EventoDeAuditoria eventoDeExito(PrimerAdminCreado creado, OrigenDelComando origen,
            Instant ahora) {
        Map<String, Object> despues = new LinkedHashMap<>();
        despues.put("rol", Rol.ADMIN.codigo());
        despues.put("estado", "ACTIVO");
        despues.put("correo", Enmascarador.correo(creado.correo().valor()));
        despues.put("correo_verificado", true);
        despues.put("telefono_verificado", true);
        agregarOrigen(despues, origen);
        return EventoDeAuditoria.nuevo(ACCION, ENTIDAD, ResultadoDeAuditoria.OK, OrigenDeAuditoria.SISTEMA, ahora)
                .sobre(creado.id().valor())
                .conDatos(null, despues);
    }

    /** Un rechazo tambien deja rastro (docs/83 U2): quien lo intento, desde donde y por que no. */
    private static EventoDeAuditoria eventoDeRechazo(ErrorDominio rechazo, SolicitudDePrimerAdmin solicitud,
            OrigenDelComando origen, Instant ahora) {
        Map<String, Object> despues = new LinkedHashMap<>();
        despues.put("motivo", rechazo.getClass().getSimpleName());
        despues.put("correo", Enmascarador.correo(solicitud.correo()));
        agregarOrigen(despues, origen);
        return EventoDeAuditoria.nuevo(ACCION, ENTIDAD, ResultadoDeAuditoria.NEGADO, OrigenDeAuditoria.SISTEMA, ahora)
                .conDatos(null, despues);
    }

    private static void agregarOrigen(Map<String, Object> datos, OrigenDelComando origen) {
        datos.put("usuario_del_sistema", origen.usuarioDelSistema());
        datos.put("host", origen.host());
        if (origen.viaSudoDe() != null) {
            datos.put("via_sudo_de", origen.viaSudoDe());
        }
    }
}
