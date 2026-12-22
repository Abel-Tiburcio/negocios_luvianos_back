package mx.rutaluvianos.identidad.application.caso;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.identidad.application.dto.InvitacionAceptada;
import mx.rutaluvianos.identidad.application.dto.RolAsignado;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAceptacionConSesion;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAltaPorInvitacion;
import mx.rutaluvianos.identidad.application.port.entrada.AceptarInvitacion;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorId;
import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioInvitaciones;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.application.port.salida.SesionesVivas;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaDeInvitaciones;
import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.application.soporte.HuellaDeToken;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.domain.error.InvitacionInvalida;
import mx.rutaluvianos.identidad.domain.error.InvitacionRequiereSesion;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado;
import mx.rutaluvianos.identidad.domain.error.UsuarioNoActivo;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Invitacion;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.ReglasDeInvitacion;
import mx.rutaluvianos.identidad.domain.politica.SegundoPasoObligatorio;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.PermisoUsado;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Aceptar una invitación (docs/83 I11 a I13, I16 a I22; decisiones 254, 257 y 258).
 *
 * <p><strong>Dos caminos, una sola regla de fondo.</strong> Sin cuenta: se crean la cuenta (con el correo
 * <em>ya verificado</em>: el enlace llegó a ese correo) y el rol. Con cuenta: quien tiene la sesión acepta
 * (el rol no se da solo al abrir el enlace) y el enlace tiene que ser de <em>su</em> correo.</p>
 *
 * <p><strong>Un enlace que no sirve responde siempre lo mismo</strong> ({@link InvitacionInvalida}): inventado,
 * vencido, gastado, anulado, de otra persona, o de alguien que ya no puede invitar (si el dueño perdió su
 * negocio entre la invitación y el clic, el enlace ya no vale). Todos esos casos recorren el mismo camino
 * —buscar por huella, comprobar, rechazar— y dejan el mismo rastro interno.</p>
 *
 * <p><strong>Un solo uso, atómico</strong> (I11): el enlace se gasta con una escritura condicionada
 * ({@code PENDIENTE} → {@code ACEPTADA}) <em>antes</em> de crear nada. De dos aceptaciones simultáneas solo
 * una la gasta; la otra espera el candado de esa fila, ve que ya no es {@code PENDIENTE} y se rechaza sin
 * dejar cuenta ni rol. Todo va en una transacción con su auditoría ({@link OperacionAuditada}, decisión 254).</p>
 *
 * <p><strong>Segundo paso:</strong> un rol de plataforma no abre nada por sí solo. Quien lo recibe tiene
 * que activar el segundo paso al iniciar sesión (cambio S), y sus sesiones vivas se cierran como en
 * {@code AsignarRol} (decisión D-S4): un acceso anterior no trae la marca.</p>
 */
public final class ServicioAceptarInvitacion implements AceptarInvitacion {

    private final RepositorioInvitaciones invitaciones;
    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final ServicioHash servicioHash;
    private final GeneradorId generadorId;
    private final PublicadorEventos publicador;
    private final SesionesVivas sesionesVivas;
    private final SesionesRevocadas revocadas;
    private final OperacionAuditada auditada;
    private final Reloj reloj;
    private final Duration vigenciaDelAcceso;

    /**
     * @param vigenciaDelAcceso cuánto se recuerda cada {@code sid} cerrado en la lista negra (la vida de su acceso)
     */
    public ServicioAceptarInvitacion(RepositorioInvitaciones invitaciones,
            RepositorioUsuarios usuarios,
            RepositorioRoles roles,
            ServicioHash servicioHash,
            GeneradorId generadorId,
            PublicadorEventos publicador,
            SesionesVivas sesionesVivas,
            SesionesRevocadas revocadas,
            OperacionAuditada auditada,
            Reloj reloj,
            Duration vigenciaDelAcceso) {
        this.invitaciones = Objects.requireNonNull(invitaciones, "El repositorio de invitaciones es obligatorio");
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.generadorId = Objects.requireNonNull(generadorId, "El generador de id es obligatorio");
        this.publicador = Objects.requireNonNull(publicador, "El publicador de eventos es obligatorio");
        this.sesionesVivas = Objects.requireNonNull(sesionesVivas,
                "El listado de sesiones vivas es obligatorio");
        this.revocadas = Objects.requireNonNull(revocadas, "La lista de sesiones revocadas es obligatoria");
        this.auditada = Objects.requireNonNull(auditada, "La operación auditada es obligatoria");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        Objects.requireNonNull(vigenciaDelAcceso, "La vigencia del acceso es obligatoria");
        if (vigenciaDelAcceso.isZero() || vigenciaDelAcceso.isNegative()) {
            throw new IllegalArgumentException(
                    "La vigencia del acceso tiene que ser mayor que cero: %s".formatted(vigenciaDelAcceso));
        }
        this.vigenciaDelAcceso = vigenciaDelAcceso;
    }

    @Override
    public InvitacionAceptada crearCuentaYAceptar(SolicitudDeAltaPorInvitacion solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de alta es obligatoria");
        Instant ahora = reloj.ahora();
        Rastro rastro = new Rastro();

        Hecha hecha = auditada.ejecutar(
                () -> altaDentro(solicitud, ahora, rastro),
                resultado -> eventoDeExito(resultado, ahora, solicitud.ip(), solicitud.userAgent()),
                rechazo -> eventoDeRechazo(rechazo, rastro, null, ahora, solicitud.ip(),
                        solicitud.userAgent()));

        // Fuera de la transacción, con las filas confirmadas (como RegistrarUsuario): los eventos no se deshacen.
        publicador.publicar(hecha.eventosDeLaCuenta());
        return hecha.resultado();
    }

    @Override
    public InvitacionAceptada aceptarConSesion(SolicitudDeAceptacionConSesion solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de aceptación es obligatoria");
        Objects.requireNonNull(solicitud.quien(), "Quien acepta es obligatorio");
        Instant ahora = reloj.ahora();
        Rastro rastro = new Rastro();

        Hecha hecha = auditada.ejecutar(
                () -> aceptarDentro(solicitud, ahora, rastro),
                resultado -> eventoDeExito(resultado, ahora, solicitud.ip(), solicitud.userAgent()),
                rechazo -> eventoDeRechazo(rechazo, rastro, solicitud.quien().valor(), ahora,
                        solicitud.ip(), solicitud.userAgent()));
        return hecha.resultado();
    }

    // ------------------------------------------------------------------
    // Dentro de la transacción
    // ------------------------------------------------------------------

    private Hecha altaDentro(SolicitudDeAltaPorInvitacion solicitud, Instant ahora, Rastro rastro) {
        Invitacion invitacion = localizar(solicitud.token(), ahora, rastro);

        // Decisión 258: si ya tiene cuenta, no se le crea otra ni se le da el rol por abrir el enlace.
        if (usuarios.existeCorreo(invitacion.correo())) {
            throw new InvitacionRequiereSesion();
        }

        // Los datos que escribe la persona, con las mismas reglas del registro (I17).
        NombrePersona nombre = new NombrePersona(solicitud.nombre(), solicitud.apellidos());
        Telefono telefono = new Telefono(solicitud.telefono());
        Contrasena contrasena = new Contrasena(solicitud.contrasena());
        if (usuarios.existeTelefono(telefono)) {
            throw new TelefonoYaRegistrado("Ese teléfono ya tiene una cuenta");
        }

        UsuarioId id = generadorId.generar();
        // Se gasta ANTES de crear nada: de dos aceptaciones a la vez, la segunda espera aquí y sale.
        gastar(invitacion, id, ahora);

        Usuario usuario = Usuario.registrar(id, nombre, invitacion.correo(), telefono, contrasena,
                servicioHash.hash(solicitud.contrasena()), null, false, ahora);
        // El enlace llegó a ese correo: queda verificado. El teléfono sigue pendiente (flujo existente).
        usuario.verificarCorreo(ahora);
        usuarios.guardar(usuario);

        AsignacionDeRol asignacion = asignar(invitacion, id, ahora);
        InvitacionAceptada aceptada = new InvitacionAceptada(RolAsignado.de(asignacion), true,
                SegundoPasoObligatorio.exige(invitacion.rol()));
        return new Hecha(aceptada, invitacion, id, usuario.tomarEventos());
    }

    private Hecha aceptarDentro(SolicitudDeAceptacionConSesion solicitud, Instant ahora, Rastro rastro) {
        Usuario usuario = usuarios.buscarPorId(solicitud.quien()).orElseThrow(SesionInvalida::new);
        Invitacion invitacion = localizar(solicitud.token(), ahora, rastro);

        // I19: el enlace es para ESE correo, no para quien lo tenga en la mano. Misma respuesta que
        // un enlace inventado: no se le dice de quién era.
        if (!invitacion.esPara(usuario.correo())) {
            throw new InvitacionInvalida();
        }
        if (!usuario.estado().permiteOperar()) {
            throw new UsuarioNoActivo("Esa cuenta no está activa: actívala antes de aceptar un rol");
        }

        List<AsignacionDeRol> propios = roles.vigentesDe(usuario.id(), ahora);
        // Deny-by-default (docs/83 S22): quien ya es de plataforma acepta solo con la marca del segundo paso.
        if (!solicitud.conSegundoPaso() && SegundoPasoObligatorio.aplicaA(propios, ahora)) {
            throw new SegundoPasoRequerido();
        }
        // Regla 6 de docs/69: no dos veces el mismo rol en el mismo ámbito (409, sin gastar el enlace).
        AsignacionDeRol nueva = nuevaAsignacion(invitacion, usuario.id(), ahora);
        nueva.exigirQueNoChoqueCon(propios);

        gastar(invitacion, usuario.id(), ahora);
        roles.guardar(nueva);
        if (SegundoPasoObligatorio.exige(invitacion.rol())) {
            // Como AsignarRol (D-S4): sus accesos abiertos no traen la marca del segundo paso.
            for (SesionId viva : sesionesVivas.vivasDe(usuario.id(), ahora)) {
                revocadas.revocar(viva, ahora.plus(vigenciaDelAcceso));
            }
        }
        InvitacionAceptada aceptada = new InvitacionAceptada(RolAsignado.de(nueva), false,
                SegundoPasoObligatorio.exige(invitacion.rol()));
        return new Hecha(aceptada, invitacion, usuario.id(), List.of());
    }

    /**
     * Busca el enlace por su huella y comprueba que sirve. Es el único camino de todo rechazo por enlace:
     * inventado, vencido, gastado, anulado o con el invitador sin permiso terminan en la misma excepción.
     */
    private Invitacion localizar(String token, Instant ahora, Rastro rastro) {
        String huella = HuellaDeToken.de(token == null ? "" : token.trim());
        Invitacion invitacion = invitaciones.buscarPorHuella(huella)
                .filter(candidata -> candidata.coincideConHuella(huella))
                .orElseThrow(InvitacionInvalida::new);
        rastro.invitacion = invitacion;
        invitacion.exigirVigente(ahora);

        // Quien invitó tiene que seguir pudiendo invitar a eso (si dejó de ser dueño, el enlace ya no vale).
        List<AsignacionDeRol> rolesDelInvitador = roles.vigentesDe(new UsuarioId(invitacion.invitadoPor()), ahora);
        if (!ReglasDeInvitacion.puedeInvitar(rolesDelInvitador, invitacion.rol(),
                invitacion.negocioId().orElse(null), ahora)) {
            throw new InvitacionInvalida();
        }
        return invitacion;
    }

    /** La escritura condicionada: si otra aceptación ganó, esta no cambia nada y se rechaza. */
    private void gastar(Invitacion invitacion, UsuarioId quien, Instant ahora) {
        if (!invitaciones.gastar(invitacion.id(), quien, ahora)) {
            throw new InvitacionInvalida();
        }
    }

    private AsignacionDeRol asignar(Invitacion invitacion, UsuarioId usuarioId, Instant ahora) {
        AsignacionDeRol asignacion = nuevaAsignacion(invitacion, usuarioId, ahora);
        roles.guardar(asignacion);
        return asignacion;
    }

    /** El efecto de {@code POST /v1/roles}: la misma fábrica, con su {@code negocio_id} y quién lo dio. */
    private static AsignacionDeRol nuevaAsignacion(Invitacion invitacion, UsuarioId usuarioId, Instant ahora) {
        return AsignacionDeRol.asignar(AsignacionDeRolId.generar(), usuarioId,
                invitacion.negocioId().orElse(null), invitacion.rol(), invitacion.invitadoPor(), ahora, null);
    }

    // ------------------------------------------------------------------
    // Auditoría (sin el enlace, sin huellas y sin contraseñas)
    // ------------------------------------------------------------------

    private static EventoDeAuditoria eventoDeExito(Hecha hecha, Instant ahora, String ip, String userAgent) {
        Invitacion invitacion = hecha.invitacion();
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("rol", invitacion.rol().codigo());
        datos.put("correo", Enmascarador.correo(invitacion.correo().valor()));
        datos.put("invitadoPor", invitacion.invitadoPor().toString());
        datos.put("invitadaEn", invitacion.creadoEn().toString());
        datos.put("aceptadaEn", ahora.toString());
        datos.put("cuentaNueva", hecha.resultado().cuentaNueva());
        return AuditoriaDeInvitaciones.evento(AuditoriaDeInvitaciones.ACEPTAR, ResultadoDeAuditoria.OK,
                hecha.quienAcepto().valor(), invitacion.id().valor(), invitacion.negocioId().orElse(null),
                new PermisoUsado("invitacion", invitacion.id().toString()), ahora, ip, userAgent, datos);
    }

    private static EventoDeAuditoria eventoDeRechazo(Exception rechazo, Rastro rastro, UUID quien,
            Instant ahora, String ip, String userAgent) {
        Invitacion invitacion = rastro.invitacion;
        if (invitacion == null) {
            // Un enlace que ni existe no deja fila: cualquiera puede inventar miles y no debe inflar la auditoría.
            return null;
        }
        return AuditoriaDeInvitaciones.evento(AuditoriaDeInvitaciones.ACEPTAR, ResultadoDeAuditoria.NEGADO,
                quien, invitacion.id().valor(), invitacion.negocioId().orElse(null), null, ahora, ip, userAgent,
                AuditoriaDeInvitaciones.deRechazo(rechazo, invitacion.rol().codigo(), null));
    }

    /** Lo que se supo de la invitación antes de rechazar, para dejar el rastro (nunca el valor del enlace). */
    private static final class Rastro {
        private Invitacion invitacion;
    }

    /** Lo que sale de la transacción. */
    private record Hecha(InvitacionAceptada resultado, Invitacion invitacion, UsuarioId quienAcepto,
            List<Object> eventosDeLaCuenta) {
    }
}
