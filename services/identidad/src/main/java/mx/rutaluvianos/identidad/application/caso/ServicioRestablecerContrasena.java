package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.SolicitudDeRestablecimiento;
import mx.rutaluvianos.identidad.application.dto.TopeDeTasa;
import mx.rutaluvianos.identidad.application.port.entrada.RestablecerContrasena;
import mx.rutaluvianos.identidad.application.port.salida.AvisadorDeSeguridad;
import mx.rutaluvianos.identidad.application.port.salida.LimitadorDeTasa;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioIntentosLogin;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaDeContrasena;
import mx.rutaluvianos.identidad.application.soporte.CierreDeSesiones;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.domain.error.CodigoAgotado;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.error.CodigoVencido;
import mx.rutaluvianos.identidad.domain.error.CodigoYaUsado;
import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;
import mx.rutaluvianos.identidad.domain.error.DemasiadasPeticiones;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.LimiteDeIntentos;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Restablecer la contraseña olvidada con el código {@code RECUPERAR} que ya existe (docs/85 §2, C1 a C12;
 * decisiones 267 y 268).
 *
 * <p><strong>Una sola respuesta de rechazo</strong> (C3, C4, C10): correo sin cuenta, correo ilegible,
 * cuenta dada de baja o bloqueada, código vencido, equivocado, ya usado o de otra cuenta responden el mismo
 * {@link CodigoInvalido}, con el mismo mensaje. Y <strong>hacen el mismo trabajo</strong>: cuando no hay
 * código real que comparar se compara contra un hash ficticio, para que la respuesta tarde lo mismo y el
 * tiempo no delate quién tiene cuenta.</p>
 *
 * <p><strong>El orden importa:</strong> (1) tope por correo, cuente o no una cuenta (R8); (2) la forma de la
 * contraseña nueva, que no depende de la cuenta (C6: un código bueno no se gasta con una contraseña mala);
 * (3) el bloqueo por fallos de ese correo, que gana incluso al código correcto (C5, decisión 256);
 * (4) la cuenta; (5) todo lo que cambia, dentro de {@link OperacionAuditada}: si la auditoría falla se
 * cancela y la contraseña no cambia (C12, decisión 254).</p>
 *
 * <p><strong>Un código malo no es una excepción dentro de la transacción</strong> (igual que en el segundo
 * paso): la excepción revertiría el contador de intentos del código y la fuerza bruta nunca se agotaría.
 * Es un resultado que se guarda y se audita; la excepción se lanza ya fuera.</p>
 *
 * <p>Después de confirmar: se cortan los accesos de todas las sesiones cerradas (C7) y se manda el aviso por
 * correo (C8). Ninguno de los dos se puede deshacer, por eso van fuera de la transacción. La contraseña, el
 * código y el hash no entran a la auditoría ni a ningún mensaje.</p>
 */
public final class ServicioRestablecerContrasena implements RestablecerContrasena {

    /** Prefijo de la llave de intentos: separa estos fallos de los del inicio de sesión. */
    static final String PREFIJO_INTENTOS = "restablecer:";
    private static final int LARGO_MAXIMO_LLAVE = 254;
    private static final System.Logger REGISTRO = System.getLogger(ServicioRestablecerContrasena.class.getName());

    private final RepositorioUsuarios usuarios;
    private final RepositorioCodigos codigos;
    private final RepositorioIntentosLogin intentos;
    private final ServicioHash servicioHash;
    private final CierreDeSesiones cierre;
    private final AvisadorDeSeguridad avisador;
    private final OperacionAuditada auditada;
    private final LimitadorDeTasa limitador;
    private final TopeDeTasa topePorCorreo;
    private final Reloj reloj;
    /** Hash de una contraseña que nadie conoce: sirve para gastar el mismo tiempo cuando no hay código real. */
    private final String hashFicticio;

    public ServicioRestablecerContrasena(RepositorioUsuarios usuarios, RepositorioCodigos codigos,
            RepositorioIntentosLogin intentos, ServicioHash servicioHash, CierreDeSesiones cierre,
            AvisadorDeSeguridad avisador, OperacionAuditada auditada, LimitadorDeTasa limitador,
            TopeDeTasa topePorCorreo, Reloj reloj) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.codigos = Objects.requireNonNull(codigos, "El repositorio de códigos es obligatorio");
        this.intentos = Objects.requireNonNull(intentos, "El repositorio de intentos es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.cierre = Objects.requireNonNull(cierre, "El cierre de sesiones es obligatorio");
        this.avisador = Objects.requireNonNull(avisador, "El avisador de seguridad es obligatorio");
        this.auditada = Objects.requireNonNull(auditada, "La operación auditada es obligatoria");
        this.limitador = Objects.requireNonNull(limitador, "El limitador de tasa es obligatorio");
        this.topePorCorreo = Objects.requireNonNull(topePorCorreo, "El tope por correo es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        // Se calcula una vez, con el mismo hash de siempre (mismo costo que uno real).
        this.hashFicticio = servicioHash.hash("sin-cuenta-%d".formatted(System.nanoTime()));
    }

    @Override
    public void ejecutar(SolicitudDeRestablecimiento solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de restablecimiento es obligatoria");
        Instant ahora = reloj.ahora();
        String ip = textoLimpio(solicitud.ip());
        String correoEscrito = textoLimpio(solicitud.correo());
        String clave = clavePara(correoEscrito);

        // 1. Tope por correo: cuenta TODA petición, exista o no la cuenta (R8).
        LimitadorDeTasa.Decision decision = limitador.intentar(clave, topePorCorreo);
        if (!decision.permitida()) {
            throw new DemasiadasPeticiones(decision.esperar());
        }

        // 2. La contraseña nueva se valida antes de tocar nada de la cuenta (C6): el código no se gasta.
        Contrasena nueva = new Contrasena(solicitud.nuevaContrasena());

        // 3. Bloqueo por 5 fallos de este correo desde esta IP (C5): ni el código correcto sirve.
        frenarSiHaceFalta(clave, ip, ahora);

        // 4. La cuenta. Sin cuenta, ilegible, de baja o bloqueada: misma respuesta y mismo trabajo (C4, C10).
        Optional<Usuario> cuenta = buscar(correoEscrito).filter(Usuario::puedeRecibirCodigo);
        if (cuenta.isEmpty()) {
            gastarElMismoTrabajo(solicitud.codigo());
            intentos.registrar(clave, ip, false, ahora);
            throw new CodigoInvalido();
        }
        Usuario usuario = cuenta.orElseThrow();

        // 5. Todo lo que cambia va junto con su auditoría. Un rechazo también deja su fila.
        Resultado resultado = auditada.ejecutar(
                () -> aplicar(usuario.id(), solicitud, nueva, clave, ip, ahora),
                salio -> eventoDe(salio, usuario.id(), solicitud, ahora),
                rechazo -> AuditoriaDeContrasena.negado(AuditoriaDeContrasena.RESTABLECER, usuario.id(), ahora,
                        ip, solicitud.userAgent(), rechazo.getClass().getSimpleName()));

        switch (resultado) {
            case Resultado.Aplicado aplicado -> {
                // Fuera de la transacción: ni el corte de accesos ni el correo se pueden deshacer.
                cierre.cortarAccesos(aplicado.sesionesCerradas(), ahora);
                avisar(aplicado.correo());
            }
            case Resultado.Rechazado rechazado -> throw new CodigoInvalido();
        }
    }

    // ------------------------------------------------------------------
    // Dentro de la transacción
    // ------------------------------------------------------------------

    private Resultado aplicar(UsuarioId usuarioId, SolicitudDeRestablecimiento solicitud, Contrasena nueva,
            String clave, String ip, Instant ahora) {
        Usuario usuario = usuarios.buscarPorId(usuarioId).orElseThrow(CodigoInvalido::new);
        Optional<CodigoAcceso> vigente = codigos.buscarVigente(usuarioId, TipoCodigo.RECUPERAR);
        if (vigente.isEmpty()) {
            gastarElMismoTrabajo(solicitud.codigo());
            intentos.registrar(clave, ip, false, ahora);
            return new Resultado.Rechazado("SinCodigo");
        }
        CodigoAcceso codigo = vigente.orElseThrow();
        boolean coincide = servicioHash.coincide(textoLimpio(solicitud.codigo()), codigo.hash());
        try {
            // El dominio decide: usado, agotado, vencido o equivocado (un fallo suma un intento al código).
            codigo.validarCon(coincide, ahora);
        } catch (CodigoInvalido | CodigoVencido | CodigoAgotado | CodigoYaUsado noSirve) {
            // El conteo del código y el fallo del correo SE QUEDAN: por eso no es una excepción aquí.
            codigos.guardar(codigo);
            intentos.registrar(clave, ip, false, ahora);
            return new Resultado.Rechazado(noSirve.getClass().getSimpleName());
        }

        // Código bueno: ahora sí las reglas de la contraseña que dependen de la cuenta (no igual al
        // correo ni al teléfono). Si falla, la excepción revierte todo y el código queda sin gastar.
        nueva.validarDistintaDe(usuario.correo(), usuario.telefono());

        usuario.cambiarContrasena(servicioHash.hash(solicitud.nuevaContrasena()), ahora);
        usuarios.guardar(usuario);
        codigos.guardar(codigo);
        intentos.registrar(clave, ip, true, ahora);
        List<SesionId> cerradas = cierre.cerrarEnLaBase(usuarioId, null, ahora);
        return new Resultado.Aplicado(usuario.correo(), cerradas);
    }

    private static EventoDeAuditoria eventoDe(Resultado resultado,
            UsuarioId usuarioId, SolicitudDeRestablecimiento solicitud, Instant ahora) {
        return switch (resultado) {
            case Resultado.Aplicado aplicado -> AuditoriaDeContrasena.ok(AuditoriaDeContrasena.RESTABLECER,
                    usuarioId, ahora, textoLimpio(solicitud.ip()), solicitud.userAgent(),
                    Map.of("cerradas", aplicado.sesionesCerradas().size()));
            case Resultado.Rechazado rechazado -> AuditoriaDeContrasena.negado(AuditoriaDeContrasena.RESTABLECER,
                    usuarioId, ahora, textoLimpio(solicitud.ip()), solicitud.userAgent(), rechazado.motivo());
        };
    }

    // ------------------------------------------------------------------
    // Ayudas
    // ------------------------------------------------------------------

    /** Las dos ventanas de la política, por correo + IP: la misma que usa el inicio de sesión. */
    private void frenarSiHaceFalta(String clave, String ip, Instant ahora) {
        int en15Minutos = intentos.contarFallidos(clave, ip, ahora.minus(LimiteDeIntentos.PAUSA));
        int enUnaHora = intentos.contarFallidos(clave, ip, ahora.minus(LimiteDeIntentos.PAUSA_LARGA));
        LimiteDeIntentos.puedeIntentar(en15Minutos, enUnaHora);
    }

    /** Una comparación de Argon2id con un hash que nadie conoce: cuesta lo mismo que una real. */
    private void gastarElMismoTrabajo(String codigoEscrito) {
        servicioHash.coincide(textoLimpio(codigoEscrito), hashFicticio);
    }

    /** Un correo ilegible es «no hay cuenta»: el formato no debe delatar nada. */
    private Optional<Usuario> buscar(String correoEscrito) {
        try {
            return usuarios.buscarPorCorreo(new Correo(correoEscrito));
        } catch (CorreoInvalido ilegible) {
            return Optional.empty();
        }
    }

    /** La llave del tope y de los fallos: el correo en minúsculas y con largo acotado (la memoria no crece con basura). */
    private static String clavePara(String correoEscrito) {
        String normalizado = correoEscrito.toLowerCase(Locale.ROOT);
        if (normalizado.length() > LARGO_MAXIMO_LLAVE) {
            normalizado = normalizado.substring(0, LARGO_MAXIMO_LLAVE);
        }
        return PREFIJO_INTENTOS + normalizado;
    }

    private void avisar(Correo correo) {
        try {
            avisador.avisarCambioDeContrasena(correo);
        } catch (RuntimeException falloDelAviso) {
            // La contraseña ya cambió: un correo que no sale no la deshace. Solo la clase, nunca el mensaje.
            REGISTRO.log(System.Logger.Level.WARNING, "No se pudo mandar el aviso de cambio de contraseña: {0}",
                    falloDelAviso.getClass().getName());
        }
    }

    private static String textoLimpio(String texto) {
        return texto == null ? "" : texto.trim();
    }

    /** Cómo termina la transacción: se cambió, o el código no sirvió (y los contadores quedaron guardados). */
    private sealed interface Resultado {

        record Aplicado(Correo correo, List<SesionId> sesionesCerradas) implements Resultado {
        }

        record Rechazado(String motivo) implements Resultado {
        }
    }
}
