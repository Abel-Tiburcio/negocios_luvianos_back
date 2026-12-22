package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.SolicitudDeCambioDeContrasena;
import mx.rutaluvianos.identidad.application.port.entrada.CambiarContrasena;
import mx.rutaluvianos.identidad.application.port.salida.AvisadorDeSeguridad;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioIntentosLogin;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaDeContrasena;
import mx.rutaluvianos.identidad.application.soporte.CierreDeSesiones;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.domain.error.ContrasenaActualIncorrecta;
import mx.rutaluvianos.identidad.domain.error.ContrasenaDebil;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.LimiteDeIntentos;
import mx.rutaluvianos.identidad.domain.politica.SegundoPasoObligatorio;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Cambiar la contraseña con la sesión abierta, pidiendo la actual (docs/85 §3, W1 a W8; decisión 269).
 *
 * <p><strong>Solo cambia la de quien tiene la sesión:</strong> la persona sale del token
 * ({@link SolicitudDeCambioDeContrasena#usuarioId()}), nunca del cuerpo (W8).</p>
 *
 * <p><strong>La actual equivocada cuenta para la política de intentos</strong> (W2): 5 fallos bloquean 15
 * minutos, y durante el bloqueo ni la actual correcta sirve. Se cuenta por cuenta (sin mirar la IP): quien
 * robó una sesión no debe poder probar contraseñas desde cinco IP distintas. Un fallo no es una excepción
 * dentro de la transacción (revertiría el conteo): es un resultado que se guarda y se audita.</p>
 *
 * <p><strong>La nueva no puede ser igual a la actual</strong> (W3): se comprueba <em>después</em> de
 * verificar la actual, para que la diferencia entre «actual mala» y «nueva repetida» no sirva para
 * adivinarla. Un cambio bueno cierra las <em>demás</em> sesiones y deja viva la actual (W4); su auditoría
 * va en la misma transacción (decisión 254) y el aviso por correo sale después (W7).</p>
 */
public final class ServicioCambiarContrasena implements CambiarContrasena {

    /** Prefijo de la llave de intentos: separa estos fallos de los del inicio de sesión. */
    static final String PREFIJO_INTENTOS = "cambio:";
    private static final System.Logger REGISTRO = System.getLogger(ServicioCambiarContrasena.class.getName());

    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final RepositorioIntentosLogin intentos;
    private final ServicioHash servicioHash;
    private final CierreDeSesiones cierre;
    private final AvisadorDeSeguridad avisador;
    private final OperacionAuditada auditada;
    private final Reloj reloj;

    public ServicioCambiarContrasena(RepositorioUsuarios usuarios, RepositorioRoles roles,
            RepositorioIntentosLogin intentos, ServicioHash servicioHash, CierreDeSesiones cierre,
            AvisadorDeSeguridad avisador, OperacionAuditada auditada, Reloj reloj) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.intentos = Objects.requireNonNull(intentos, "El repositorio de intentos es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.cierre = Objects.requireNonNull(cierre, "El cierre de sesiones es obligatorio");
        this.avisador = Objects.requireNonNull(avisador, "El avisador de seguridad es obligatorio");
        this.auditada = Objects.requireNonNull(auditada, "La operación auditada es obligatoria");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
    }

    @Override
    public void ejecutar(SolicitudDeCambioDeContrasena solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de cambio es obligatoria");
        Objects.requireNonNull(solicitud.usuarioId(), "La persona de la sesión es obligatoria");
        Objects.requireNonNull(solicitud.sesionActual(), "La sesión actual es obligatoria");
        Instant ahora = reloj.ahora();
        UsuarioId usuarioId = solicitud.usuarioId();
        String ip = textoLimpio(solicitud.ip());

        // Deny-by-default (docs/83 S22, W6): si la BASE dice que es de plataforma, el acceso tiene que traer
        // la marca del segundo paso, aunque el token sea de antes de recibir el rol.
        if (!solicitud.conSegundoPaso()
                && SegundoPasoObligatorio.aplicaA(roles.vigentesDe(usuarioId, ahora), ahora)) {
            throw new SegundoPasoRequerido();
        }

        // Una sesión de una cuenta que ya no existe o ya no puede entrar no sirve.
        Usuario cuenta = usuarios.buscarPorId(usuarioId).filter(Usuario::puedeEntrar)
                .orElseThrow(SesionInvalida::new);
        String clave = PREFIJO_INTENTOS + cuenta.correo().valor().toLowerCase(Locale.ROOT);

        // La forma de la nueva no depende de la actual: 400 sin contar fallo.
        Contrasena nueva = new Contrasena(solicitud.nueva());

        // Bloqueo por 5 fallos (W2): gana incluso a la actual correcta.
        frenarSiHaceFalta(clave, ahora);

        Resultado resultado = auditada.ejecutar(
                () -> aplicar(usuarioId, solicitud, nueva, clave, ip, ahora),
                salio -> eventoDe(salio, usuarioId, solicitud, ip, ahora),
                rechazo -> AuditoriaDeContrasena.negado(AuditoriaDeContrasena.CAMBIAR, usuarioId, ahora, ip,
                        solicitud.userAgent(), rechazo.getClass().getSimpleName()));

        switch (resultado) {
            case Resultado.Aplicado aplicado -> {
                cierre.cortarAccesos(aplicado.sesionesCerradas(), ahora);
                avisar(aplicado.correo());
            }
            case Resultado.ActualIncorrecta incorrecta -> throw new ContrasenaActualIncorrecta();
        }
    }

    private Resultado aplicar(UsuarioId usuarioId, SolicitudDeCambioDeContrasena solicitud, Contrasena nueva,
            String clave, String ip, Instant ahora) {
        Usuario usuario = usuarios.buscarPorId(usuarioId).filter(Usuario::puedeEntrar)
                .orElseThrow(SesionInvalida::new);
        String hashActual = usuario.contrasenaHash();
        String actual = solicitud.actual() == null ? "" : solicitud.actual();

        // Una cuenta sin contraseña (solo entra por código) no puede coincidir con nada.
        boolean coincide = hashActual != null && !actual.isEmpty() && servicioHash.coincide(actual, hashActual);
        if (!coincide) {
            intentos.registrar(clave, ip, false, ahora);
            return new Resultado.ActualIncorrecta();
        }

        nueva.validarDistintaDe(usuario.correo(), usuario.telefono());
        if (servicioHash.coincide(solicitud.nueva(), hashActual)) {
            throw new ContrasenaDebil("La contraseña nueva tiene que ser distinta a la actual");
        }

        usuario.cambiarContrasena(servicioHash.hash(solicitud.nueva()), ahora);
        usuarios.guardar(usuario);
        intentos.registrar(clave, ip, true, ahora);
        List<SesionId> cerradas = cierre.cerrarEnLaBase(usuarioId, solicitud.sesionActual(), ahora);
        return new Resultado.Aplicado(usuario.correo(), cerradas);
    }

    private static EventoDeAuditoria eventoDe(Resultado resultado,
            UsuarioId usuarioId, SolicitudDeCambioDeContrasena solicitud, String ip, Instant ahora) {
        return switch (resultado) {
            case Resultado.Aplicado aplicado -> AuditoriaDeContrasena.ok(AuditoriaDeContrasena.CAMBIAR,
                    usuarioId, ahora, ip, solicitud.userAgent(),
                    Map.of("cerradas", aplicado.sesionesCerradas().size()));
            case Resultado.ActualIncorrecta incorrecta -> AuditoriaDeContrasena.negado(
                    AuditoriaDeContrasena.CAMBIAR, usuarioId, ahora, ip, solicitud.userAgent(),
                    ContrasenaActualIncorrecta.class.getSimpleName());
        };
    }

    /** Las dos ventanas de la política, por cuenta (sin IP): la misma {@link LimiteDeIntentos} del login. */
    private void frenarSiHaceFalta(String clave, Instant ahora) {
        int en15Minutos = intentos.contarFallidos(clave, null, ahora.minus(LimiteDeIntentos.PAUSA));
        int enUnaHora = intentos.contarFallidos(clave, null, ahora.minus(LimiteDeIntentos.PAUSA_LARGA));
        LimiteDeIntentos.puedeIntentar(en15Minutos, enUnaHora);
    }

    private void avisar(Correo correo) {
        try {
            avisador.avisarCambioDeContrasena(correo);
        } catch (RuntimeException falloDelAviso) {
            REGISTRO.log(System.Logger.Level.WARNING, "No se pudo mandar el aviso de cambio de contraseña: {0}",
                    falloDelAviso.getClass().getName());
        }
    }

    private static String textoLimpio(String texto) {
        return texto == null ? "" : texto.trim();
    }

    private sealed interface Resultado {

        record Aplicado(Correo correo, List<SesionId> sesionesCerradas) implements Resultado {
        }

        record ActualIncorrecta() implements Resultado {
        }
    }
}
