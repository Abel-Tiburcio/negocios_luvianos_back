package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.SolicitudDeCambioForzoso;
import mx.rutaluvianos.identidad.application.port.entrada.CompletarCambioDeContrasena;
import mx.rutaluvianos.identidad.application.port.salida.AvisadorDeSeguridad;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaDeContrasena;
import mx.rutaluvianos.identidad.application.soporte.CierreDeSesiones;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.domain.error.ContrasenaDebil;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Cambiar la contraseña temporal con el acceso intermedio de propósito {@code cambio-contrasena}
 * (docs/85 §4, T2, T4, T5; decisión 270; cierra el caso A7 de docs/83).
 *
 * <p>La persona sale del {@code sub} del intermedio. El caso de uso vuelve a mirar <strong>la base</strong>,
 * no el token: la contraseña tiene que seguir siendo una temporal <em>vigente</em> y la cuenta tiene que
 * poder entrar; si no (ya se cambió por otro camino, caducó, la cuenta se bloqueó) el intermedio no sirve y
 * se responde 401 como cualquier acceso inválido.</p>
 *
 * <p><strong>El intermedio se gasta solo si el cambio sale bien</strong> (un solo uso, T2): una contraseña
 * mala (T5, igual a la temporal) devuelve 400 y deja reintentar dentro de sus 10 minutos. Gastarlo mete su
 * {@code jti} en la lista negra hasta que habría vencido. La auditoría va en la misma transacción
 * (decisión 254); el cambio apaga la marca de temporal en el agregado, y cierra cualquier sesión viva
 * (por si alguien entró de alguna forma con la temporal) antes de dejar entrar con la nueva.</p>
 */
public final class ServicioCompletarCambioDeContrasena implements CompletarCambioDeContrasena {

    private static final System.Logger REGISTRO =
            System.getLogger(ServicioCompletarCambioDeContrasena.class.getName());

    private final RepositorioUsuarios usuarios;
    private final ServicioHash servicioHash;
    private final CierreDeSesiones cierre;
    private final SesionesRevocadas intermediosGastados;
    private final AvisadorDeSeguridad avisador;
    private final OperacionAuditada auditada;
    private final Reloj reloj;

    public ServicioCompletarCambioDeContrasena(RepositorioUsuarios usuarios, ServicioHash servicioHash,
            CierreDeSesiones cierre, SesionesRevocadas intermediosGastados, AvisadorDeSeguridad avisador,
            OperacionAuditada auditada, Reloj reloj) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.cierre = Objects.requireNonNull(cierre, "El cierre de sesiones es obligatorio");
        this.intermediosGastados = Objects.requireNonNull(intermediosGastados,
                "La lista de accesos gastados es obligatoria");
        this.avisador = Objects.requireNonNull(avisador, "El avisador de seguridad es obligatorio");
        this.auditada = Objects.requireNonNull(auditada, "La operación auditada es obligatoria");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
    }

    @Override
    public void ejecutar(SolicitudDeCambioForzoso solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de cambio es obligatoria");
        Objects.requireNonNull(solicitud.usuarioId(), "La persona del acceso intermedio es obligatoria");
        Instant ahora = reloj.ahora();
        UsuarioId usuarioId = solicitud.usuarioId();
        String ip = solicitud.ip() == null ? "" : solicitud.ip().trim();

        // La forma de la contraseña no depende de la cuenta (400 antes de gastar nada).
        Contrasena nueva = new Contrasena(solicitud.nueva());

        Aplicado aplicado = auditada.ejecutar(
                () -> aplicar(usuarioId, solicitud, nueva, ahora),
                salio -> AuditoriaDeContrasena.ok(AuditoriaDeContrasena.CAMBIAR_TEMPORAL, usuarioId, ahora, ip,
                        solicitud.userAgent(), Map.of("cerradas", salio.sesionesCerradas().size())),
                rechazo -> AuditoriaDeContrasena.negado(AuditoriaDeContrasena.CAMBIAR_TEMPORAL, usuarioId,
                        ahora, ip, solicitud.userAgent(), rechazo.getClass().getSimpleName()));

        // Ya confirmado: el acceso intermedio se gasta (un solo uso), se cortan los accesos y se avisa.
        gastarElIntermedio(solicitud);
        cierre.cortarAccesos(aplicado.sesionesCerradas(), ahora);
        avisar(aplicado.correo());
    }

    private Aplicado aplicar(UsuarioId usuarioId, SolicitudDeCambioForzoso solicitud, Contrasena nueva,
            Instant ahora) {
        Usuario usuario = usuarios.buscarPorId(usuarioId).filter(Usuario::puedeEntrar)
                .orElseThrow(SesionInvalida::new);
        // Solo sirve mientras la contraseña siga siendo una temporal VIGENTE (T2, T7).
        if (!usuario.contrasenaTemporalVigente(ahora)) {
            throw new SesionInvalida();
        }
        nueva.validarDistintaDe(usuario.correo(), usuario.telefono());
        // T5: la nueva no puede ser la temporal. El hash lleva sal, así que se compara con el puerto.
        if (usuario.contrasenaHash() != null && servicioHash.coincide(solicitud.nueva(), usuario.contrasenaHash())) {
            throw new ContrasenaDebil("La contraseña nueva tiene que ser distinta a la temporal");
        }

        usuario.cambiarContrasena(servicioHash.hash(solicitud.nueva()), ahora);
        usuarios.guardar(usuario);
        List<SesionId> cerradas = cierre.cerrarEnLaBase(usuarioId, null, ahora);
        return new Aplicado(usuario.correo(), cerradas);
    }

    /** El {@code jti} del intermedio entra en la lista negra hasta su propio vencimiento. */
    private void gastarElIntermedio(SolicitudDeCambioForzoso solicitud) {
        if (solicitud.desafioId() == null || solicitud.desafioExpira() == null) {
            return;
        }
        intermediosGastados.revocar(SesionId.de(solicitud.desafioId()), solicitud.desafioExpira());
    }

    private void avisar(Correo correo) {
        try {
            avisador.avisarCambioDeContrasena(correo);
        } catch (RuntimeException falloDelAviso) {
            REGISTRO.log(System.Logger.Level.WARNING, "No se pudo mandar el aviso de cambio de contraseña: {0}",
                    falloDelAviso.getClass().getName());
        }
    }

    private record Aplicado(Correo correo, List<SesionId> sesionesCerradas) {
    }
}
