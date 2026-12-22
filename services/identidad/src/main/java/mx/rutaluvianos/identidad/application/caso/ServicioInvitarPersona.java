package mx.rutaluvianos.identidad.application.caso;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.InvitacionCreada;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeInvitacion;
import mx.rutaluvianos.identidad.application.port.entrada.InvitarPersona;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorDeInvitaciones;
import mx.rutaluvianos.identidad.application.dto.TopeDeTasa;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeTokenDeInvitacion;
import mx.rutaluvianos.identidad.application.port.salida.LimitadorDeTasa;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioInvitaciones;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaDeInvitaciones;
import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.application.soporte.HuellaDeToken;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.domain.error.DemasiadasPeticiones;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Invitacion;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.ReglasDeInvitacion;
import mx.rutaluvianos.identidad.domain.politica.SegundoPasoObligatorio;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.InvitacionId;
import mx.rutaluvianos.identidad.domain.valor.PermisoUsado;

/**
 * Invitar por correo (docs/83 I1 a I10; decisiones 218, 234, 254 y 257; docs/43 acciones 10 y 13).
 *
 * <p><strong>El orden de las reglas es el de {@code AsignarRol}:</strong> primero que la petición sea
 * coherente (rol del catálogo, correo bien escrito, ámbito que cuadre: 400), luego quién pide
 * (403 {@code SIN_PERMISO_PARA_ASIGNAR}) y al final lo demás. Los permisos salen de la <strong>base</strong>
 * ({@code RepositorioRoles}), no del token, y viven en {@link ReglasDeInvitacion}.</p>
 *
 * <p><strong>No se mira si el correo tiene cuenta</strong> (I9): ni para negar ni para avisar. Existir o
 * no no cambia ni el camino, ni la respuesta, ni lo que se hace. Es lo que impide usar este endpoint
 * para averiguar quién está registrado.</p>
 *
 * <p><strong>Una sola transacción con su auditoría</strong> ({@link OperacionAuditada}, decisión 254):
 * se cierra la pendiente anterior (I8), se crea la nueva con solo la <em>huella</em> del enlace y se
 * escribe el rastro. Si la auditoría falla, no queda invitación. Un rechazo también deja su fila
 * {@code negado}. <strong>El correo sale después de confirmar</strong>: no se puede deshacer, y es el
 * único lugar donde viaja el valor del enlace.</p>
 */
public final class ServicioInvitarPersona implements InvitarPersona {

    private final RepositorioInvitaciones invitaciones;
    private final RepositorioRoles roles;
    private final RepositorioUsuarios usuarios;
    private final GeneradorDeTokenDeInvitacion generadorDeToken;
    private final EnviadorDeInvitaciones enviador;
    private final OperacionAuditada auditada;
    private final Reloj reloj;
    private final Duration vigencia;
    private final LimitadorDeTasa limitador;
    private final TopeDeTasa topePorInvitador;

    /**
     * @param vigencia         cuánto dura el enlace (48 h, decisión 257); viene de la configuración
     * @param limitador        límite de tasa (docs/85 §5, R7)
     * @param topePorInvitador cuántas invitaciones puede mandar cada persona por ventana (20 por hora por
     *                         defecto, decisión 272); viene de la configuración, nunca fijo
     */
    public ServicioInvitarPersona(RepositorioInvitaciones invitaciones,
            RepositorioRoles roles,
            RepositorioUsuarios usuarios,
            GeneradorDeTokenDeInvitacion generadorDeToken,
            EnviadorDeInvitaciones enviador,
            OperacionAuditada auditada,
            Reloj reloj,
            Duration vigencia,
            LimitadorDeTasa limitador,
            TopeDeTasa topePorInvitador) {
        this.invitaciones = Objects.requireNonNull(invitaciones, "El repositorio de invitaciones es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.generadorDeToken = Objects.requireNonNull(generadorDeToken,
                "El generador del enlace es obligatorio");
        this.enviador = Objects.requireNonNull(enviador, "El enviador de invitaciones es obligatorio");
        this.auditada = Objects.requireNonNull(auditada, "La operación auditada es obligatoria");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        Objects.requireNonNull(vigencia, "La vigencia de la invitación es obligatoria");
        if (vigencia.isZero() || vigencia.isNegative()) {
            throw new IllegalArgumentException(
                    "La vigencia de la invitación tiene que ser mayor que cero: %s".formatted(vigencia));
        }
        this.vigencia = vigencia;
        this.limitador = Objects.requireNonNull(limitador, "El limitador de tasa es obligatorio");
        this.topePorInvitador = Objects.requireNonNull(topePorInvitador, "El tope por invitador es obligatorio");
    }

    @Override
    public InvitacionCreada ejecutar(SolicitudDeInvitacion solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de invitación es obligatoria");
        Objects.requireNonNull(solicitud.invitador(), "Quien invita es obligatorio");
        Instant ahora = reloj.ahora();

        // Tope por quien invita (R7): ANTES de la operación auditada, a propósito. Un 429 no se audita
        // (R12, decisión 274): la auditoría es inmutable y quien insiste no debe poder inflarla.
        LimitadorDeTasa.Decision decision = limitador.intentar(
                "invitar:%s".formatted(solicitud.invitador().valor()), topePorInvitador);
        if (!decision.permitida()) {
            throw new DemasiadasPeticiones(decision.esperar());
        }

        Creada creada = auditada.ejecutar(
                () -> crear(solicitud, ahora),
                hecha -> eventoDeExito(solicitud, hecha, ahora),
                rechazo -> AuditoriaDeInvitaciones.evento(AuditoriaDeInvitaciones.INVITAR,
                        ResultadoDeAuditoria.NEGADO, solicitud.invitador().valor(), null,
                        solicitud.negocioId(), null, ahora, solicitud.ip(), solicitud.userAgent(),
                        AuditoriaDeInvitaciones.deRechazo(rechazo, codigoSiExiste(solicitud.rol()),
                                Enmascarador.correo(solicitud.correo()))));

        // Fuera de la transacción: el correo no se deshace. Aquí, y solo aquí, viaja el valor del enlace.
        Invitacion invitacion = creada.invitacion();
        enviador.enviarPorCorreo(invitacion.correo(), creada.token(), invitacion.rol(),
                invitacion.negocioId().orElse(null), invitacion.venceEn());

        return new InvitacionCreada(invitacion.id(), invitacion.rol(),
                invitacion.negocioId().orElse(null), Enmascarador.correo(invitacion.correo().valor()),
                invitacion.venceEn());
    }

    private Creada crear(SolicitudDeInvitacion solicitud, Instant ahora) {
        List<AsignacionDeRol> rolesDeQuienInvita = roles.vigentesDe(solicitud.invitador(), ahora);

        // Deny-by-default (docs/83 S22): si la BASE dice que quien invita es de plataforma, su acceso
        // tiene que traer la marca del segundo paso, aunque el token sea de antes de recibir el rol.
        if (!solicitud.conSegundoPaso() && SegundoPasoObligatorio.aplicaA(rolesDeQuienInvita, ahora)) {
            throw new SegundoPasoRequerido();
        }

        // 1. La petición es coherente antes de hablar de permisos (como AsignarRol).
        Rol rol = Rol.deCodigo(solicitud.rol());
        Correo correo = new Correo(solicitud.correo());
        Invitacion.exigirAmbito(rol, solicitud.negocioId());

        // 2. Quién puede, y hasta dónde llega su techo (I2 a I7).
        ReglasDeInvitacion.exigirPuedeInvitar(solicitud.invitador(), rolesDeQuienInvita, rol,
                solicitud.negocioId(), ahora);

        // 3. Nadie se invita a sí mismo. Solo se compara con el correo de QUIEN INVITA, nunca se busca
        // la cuenta del invitado (I9).
        usuarios.buscarPorId(solicitud.invitador()).map(Usuario::correo)
                .ifPresent(propio -> ReglasDeInvitacion.exigirQueNoSeInviteASiMismo(propio, correo));

        // 4. El enlace: el valor sale solo hacia el correo; lo que se guarda es su huella.
        String token = generadorDeToken.generar();
        int anuladas = invitaciones.cerrarPendientes(correo, rol, solicitud.negocioId(), ahora);
        Invitacion invitacion = Invitacion.invitar(InvitacionId.generar(), correo, rol,
                solicitud.negocioId(), solicitud.invitador().valor(), HuellaDeToken.de(token), ahora,
                vigencia);
        invitaciones.guardar(invitacion);
        return new Creada(invitacion, token, anuladas);
    }

    private static EventoDeAuditoria eventoDeExito(SolicitudDeInvitacion solicitud, Creada creada,
            Instant ahora) {
        Invitacion invitacion = creada.invitacion();
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("rol", invitacion.rol().codigo());
        datos.put("correo", Enmascarador.correo(invitacion.correo().valor()));
        datos.put("venceEn", invitacion.venceEn().toString());
        datos.put("anuladas", creada.anuladas());
        String permiso = invitacion.negocioId().isPresent() ? Rol.DUENO.codigo() : Rol.ADMIN.codigo();
        return AuditoriaDeInvitaciones.evento(AuditoriaDeInvitaciones.INVITAR, ResultadoDeAuditoria.OK,
                solicitud.invitador().valor(), invitacion.id().valor(),
                invitacion.negocioId().orElse(null), new PermisoUsado("rol", permiso), ahora,
                solicitud.ip(), solicitud.userAgent(), datos);
    }

    /** El código del rol si es del catálogo; un valor inventado nunca se copia a la auditoría. */
    private static String codigoSiExiste(String rol) {
        return Rol.buscar(rol).map(Rol::codigo).orElse("(desconocido)");
    }

    /** Lo que sale de la transacción: la invitación, el valor del enlace (solo para el correo) y cuántas cerró. */
    private record Creada(Invitacion invitacion, String token, int anuladas) {

        /** El valor del enlace no se imprime nunca, ni por descuido. */
        @Override
        public String toString() {
            return "Creada[%s, anuladas=%d]".formatted(invitacion, anuladas);
        }
    }
}
