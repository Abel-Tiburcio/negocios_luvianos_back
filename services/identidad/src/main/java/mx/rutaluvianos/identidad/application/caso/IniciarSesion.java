package mx.rutaluvianos.identidad.application.caso;

import mx.rutaluvianos.identidad.application.soporte.HuellaDeToken;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.SesionIniciada;
import mx.rutaluvianos.identidad.application.dto.SolicitudInicio;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorToken;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioIntentosLogin;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.politica.LimiteDeIntentos;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;
import mx.rutaluvianos.identidad.domain.error.CredencialesInvalidas;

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
 *
 * <p><strong>Atomicidad (decision 170, docs/56 seccion 11).</strong> Una entrada correcta escribe
 * dos veces: anota el intento exitoso y guarda la sesion. Las dos van dentro de una sola
 * transaccion, mediante el puerto {@link Transaccion}: si el guardado de la sesion falla, no queda
 * ni sesion ni intento a medias, y el cliente recibe el error en vez de un token de una sesion que
 * el servidor no conoce.</p>
 *
 * <p>El token se genera <strong>fuera</strong> de la transaccion: un generador no es un dato que se
 * pueda revertir y no debe alargar el bloque de base de datos. Los intentos fallidos tambien se
 * anotan fuera de la transaccion de exito, porque su razon de ser es persistir aunque la entrada
 * falle.</p>
 */
public final class IniciarSesion {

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
    private final Transaccion transaccion;

    public IniciarSesion(RepositorioUsuarios usuarios,
                         RepositorioSesiones sesiones,
                         RepositorioIntentosLogin intentos,
                         ServicioHash servicioHash,
                         GeneradorToken generadorToken,
                         Reloj reloj,
                         Transaccion transaccion) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.sesiones = Objects.requireNonNull(sesiones, "El repositorio de sesiones es obligatorio");
        this.intentos = Objects.requireNonNull(intentos, "El repositorio de intentos es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.generadorToken = Objects.requireNonNull(generadorToken,
                "El generador de tokens es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.transaccion = Objects.requireNonNull(transaccion, "La transacción es obligatoria");
    }

    public SesionIniciada ejecutar(SolicitudInicio solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de inicio de sesión es obligatoria");
        Instant ahora = reloj.ahora();
        String ip = textoLimpio(solicitud.ip());

        // 1. Un correo mal escrito no se anuncia como tal: en esta pantalla es credencial invalida.
        Correo correo = correoDe(solicitud.correo());

        // 2. La politica se pregunta antes de mirar si la cuenta existe.
        frenarSiHaceFalta(correo, ip, ahora);

        // 3. No existe: se anota el fallo y se responde igual que una contrasena mala.
        Optional<Usuario> encontrado = usuarios.buscarPorCorreo(correo);
        if (encontrado.isEmpty()) {
            intentos.registrar(correo.valor(), ip, false, ahora);
            throw new CredencialesInvalidas();
        }
        Usuario usuario = encontrado.orElseThrow();

        // 4. La comparacion la hace la infraestructura; aqui no se ve la contrasena ni el hash.
        if (!coincide(solicitud.contrasena(), usuario)) {
            intentos.registrar(correo.valor(), ip, false, ahora);
            throw new CredencialesInvalidas();
        }

        // 5. Quien entra y con que error lo decide el agregado (decision 137): PENDIENTE y
        //    SUSPENDIDO entran; BLOQUEADO se anuncia porque ya demostro la contrasena; BAJA
        //    responde igual que una credencial mala. El caso de uso no conoce los estados.
        usuario.exigirEntradaPermitida();

        // 6. El exito se anota dentro de la transaccion del paso 8, junto con la sesion: las dos
        //    filas quedan o no queda ninguna.

        // 7 y 8. El token se muestra una vez; en la base queda solo su hash. Se genera fuera de la
        // transaccion (no es un dato que se revierta) y la sesion se guarda junto con el intento
        // exitoso en una sola transaccion: o quedan las dos filas, o no queda ninguna.
        String tokenDeSesion = generadorToken.generar();
        Sesion sesion = Sesion.abrir(SesionId.generar(), usuario.id(),
                HuellaDeToken.de(tokenDeSesion),
                solicitud.dispositivo(), ip, solicitud.recordarme(), ahora);
        transaccion.ejecutar(() -> {
            intentos.registrar(correo.valor(), ip, true, ahora);
            sesiones.guardar(sesion);
            return null;
        });

        return new SesionIniciada(tokenDeSesion,
                sesion.id(),
                sesion.expiraEn(),
                usuario.estado(),
                usuario.puedeComprar(),
                usuario.puedeVender(TIENE_ROL_DE_NEGOCIO_APROBADO),
                usuario.suspensionMotivo());
    }

    /** Paso 1: un correo ilegible es una credencial invalida, nunca {@code CorreoInvalido}. */
    private static Correo correoDe(String texto) {
        try {
            return new Correo(texto);
        } catch (CorreoInvalido ilegible) {
            throw new CredencialesInvalidas();
        }
    }

    /** Paso 2: las dos ventanas de la politica, por correo + IP (docs/55 seccion 3). */
    private void frenarSiHaceFalta(Correo correo, String ip, Instant ahora) {
        int en15Minutos = intentos.contarFallidos(
                correo.valor(), ip, ahora.minus(LimiteDeIntentos.PAUSA));
        int enUnaHora = intentos.contarFallidos(
                correo.valor(), ip, ahora.minus(LimiteDeIntentos.PAUSA_LARGA));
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

    private static String textoLimpio(String texto) {
        return texto == null ? "" : texto.trim();
    }
}
