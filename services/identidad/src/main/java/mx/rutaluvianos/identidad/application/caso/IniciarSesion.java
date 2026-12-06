package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.SesionIniciada;
import mx.rutaluvianos.identidad.application.dto.SolicitudInicio;
import mx.rutaluvianos.identidad.application.port.GeneradorToken;
import mx.rutaluvianos.identidad.application.port.Reloj;
import mx.rutaluvianos.identidad.application.port.RepositorioIntentosLogin;
import mx.rutaluvianos.identidad.application.port.RepositorioSesiones;
import mx.rutaluvianos.identidad.application.port.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.ServicioHash;
import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.LimiteDeIntentos;
import mx.rutaluvianos.identidad.domain.Sesion;
import mx.rutaluvianos.identidad.domain.SesionId;
import mx.rutaluvianos.identidad.domain.Usuario;
import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;
import mx.rutaluvianos.identidad.domain.error.CredencialesInvalidas;
import mx.rutaluvianos.identidad.domain.error.CuentaBloqueada;

/**
 * CU-04: entrar con correo y contrasena y abrir una sesion (docs/55 seccion 5).
 *
 * <p>Los ocho pasos del documento van en orden: normalizar el correo, frenar la fuerza bruta,
 * buscar a la persona, comparar la contrasena, mirar el estado, registrar el intento exitoso,
 * generar el token y <strong>guardar la sesion antes de devolver el token</strong>. Si se devolviera
 * antes de guardar, la app recibiria una sesion que el servidor no conoce.</p>
 *
 * <p><strong>Regla de seguridad:</strong> un correo inexistente, una contrasena equivocada y una
 * cuenta dada de baja dan el mismo {@link CredencialesInvalidas}, con el mismo mensaje. Si no, la
 * pantalla de entrada sirve para descubrir quien esta registrado (docs/55 seccion 2.4). La cuenta
 * {@code BLOQUEADA} si se anuncia: aqui la persona ya demostro la contrasena, que es justo la
 * consecuencia que asume la decision 136 para el endpoint sin sesion (docs/54 seccion 6.9.9).</p>
 *
 * <p>Solo lanza lo que el documento fija: {@link CredencialesInvalidas}, {@link CuentaBloqueada} y
 * los errores de la politica {@link LimiteDeIntentos}. No manda codigos, no crea perfiles y nunca
 * guarda el token en claro.</p>
 */
public final class IniciarSesion {

    /** Mensaje de docs/50 seccion 8 para una cuenta bloqueada. */
    private static final String MENSAJE_CUENTA_BLOQUEADA = "Tu cuenta está bloqueada. Escríbenos";

    /**
     * En esta entrega no existe todavia el repositorio de roles ({@code usuario_rol}, docs/39
     * seccion 4.3): el rol aprobado llega por puerto en la entrega de permisos. Mientras tanto
     * {@link Usuario#puedeVender(boolean)} recibe {@code false}, que es la respuesta honesta: nadie
     * tiene un rol aprobado que este servicio pueda comprobar (docs/55 seccion 5).
     */
    private static final boolean TIENE_ROL_DE_NEGOCIO_APROBADO = false;

    private final RepositorioUsuarios usuarios;
    private final RepositorioSesiones sesiones;
    private final RepositorioIntentosLogin intentos;
    private final ServicioHash servicioHash;
    private final GeneradorToken generadorToken;
    private final Reloj reloj;

    public IniciarSesion(RepositorioUsuarios usuarios,
                         RepositorioSesiones sesiones,
                         RepositorioIntentosLogin intentos,
                         ServicioHash servicioHash,
                         GeneradorToken generadorToken,
                         Reloj reloj) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.sesiones = Objects.requireNonNull(sesiones, "El repositorio de sesiones es obligatorio");
        this.intentos = Objects.requireNonNull(intentos, "El repositorio de intentos es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.generadorToken = Objects.requireNonNull(generadorToken,
                "El generador de tokens es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
    }

    public SesionIniciada ejecutar(SolicitudInicio solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de inicio de sesión es obligatoria");
        Instant ahora = reloj.ahora();
        String ip = textoLimpio(solicitud.ip());

        // 1. Un correo mal escrito no se anuncia como tal: en esta pantalla es credencial invalida.
        Correo correo = correoDe(solicitud.correo());

        // 2. La politica se pregunta antes de mirar si la cuenta existe.
        frenarSiHaceFalta(correo, ahora);

        // 3. No existe: se anota el fallo y se responde igual que una contrasena mala.
        Optional<Usuario> encontrado = usuarios.buscarPorCorreo(correo);
        if (encontrado.isEmpty()) {
            intentos.registrar(correo.valor(), ip, false, ahora);
            throw new CredencialesInvalidas();
        }
        Usuario usuario = encontrado.get();

        // 4. La comparacion la hace la infraestructura; aqui no se ve la contrasena ni el hash.
        if (!coincide(solicitud.contrasena(), usuario)) {
            intentos.registrar(correo.valor(), ip, false, ahora);
            throw new CredencialesInvalidas();
        }

        // 5. BLOQUEADA se anuncia (ya demostro la contrasena); BAJA no (no se revela que existe).
        //    PENDIENTE y SUSPENDIDO entran, con lo que la respuesta diga de sus permisos. No se usa
        //    usuario.puedeIniciarSesion(): el agregado deja fuera a PENDIENTE y docs/55 §5 lo deja
        //    entrar para que la app muestre "verifica tu correo".
        if (usuario.estado() == EstadoUsuario.BLOQUEADO) {
            throw new CuentaBloqueada(MENSAJE_CUENTA_BLOQUEADA);
        }
        if (usuario.estado() == EstadoUsuario.BAJA) {
            throw new CredencialesInvalidas();
        }

        // 6. El exito se anota: los fallos anteriores de este correo dejan de contar.
        intentos.registrar(correo.valor(), ip, true, ahora);

        // 7 y 8. El token se muestra una vez; en la base queda solo su hash, y la sesion se guarda
        // antes de devolver nada.
        String token = generadorToken.generar();
        Sesion sesion = Sesion.abrir(SesionId.generar(), usuario.id(), HuellaDeToken.de(token),
                solicitud.dispositivo(), ip, solicitud.recordarme(), ahora);
        sesiones.guardar(sesion);

        return new SesionIniciada(token,
                sesion.id(),
                sesion.expiraEn(),
                usuario.estado(),
                usuario.puedeComprar(),
                usuario.puedeVender(TIENE_ROL_DE_NEGOCIO_APROBADO),
                motivoSuspension(usuario));
    }

    /** Paso 1: un correo ilegible es una credencial invalida, nunca {@code CorreoInvalido}. */
    private static Correo correoDe(String texto) {
        try {
            return new Correo(texto);
        } catch (CorreoInvalido ilegible) {
            throw new CredencialesInvalidas();
        }
    }

    /** Paso 2: las dos ventanas de la politica, medidas desde "ahora" (docs/55 seccion 3). */
    private void frenarSiHaceFalta(Correo correo, Instant ahora) {
        int en15Minutos = intentos.contarFallidos(
                correo.valor(), ahora.minus(LimiteDeIntentos.PAUSA));
        int enUnaHora = intentos.contarFallidos(
                correo.valor(), ahora.minus(LimiteDeIntentos.PAUSA_LARGA));
        LimiteDeIntentos.puedeIntentar(en15Minutos, enUnaHora);
    }

    /** Una cuenta sin contrasena (solo entra por codigo) no puede coincidir con nada. */
    private boolean coincide(String contrasena, Usuario usuario) {
        String hash = usuario.contrasenaHash();
        if (contrasena == null || contrasena.isEmpty() || hash == null) {
            return false;
        }
        return servicioHash.coincide(contrasena, hash);
    }

    /**
     * Motivo de la suspension, si el estado es SUSPENDIDO (docs/55 seccion 5).
     *
     * <p>Hoy siempre vacio: el agregado {@code Usuario} no guarda el motivo, solo emite el evento
     * {@code UsuarioSuspendido} (docs/50 secciones 3.1 y 6). Devolverlo exige agregar un campo al
     * agregado aprobado, fuera de esta entrega.</p>
     */
    private static Optional<String> motivoSuspension(Usuario usuario) {
        return Optional.empty();
    }

    private static String textoLimpio(String texto) {
        return texto == null ? "" : texto.trim();
    }
}
