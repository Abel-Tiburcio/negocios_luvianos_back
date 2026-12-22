package mx.rutaluvianos.identidad.application.caso;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.CanalEnvio;
import mx.rutaluvianos.identidad.application.dto.CodigoEnviado;
import mx.rutaluvianos.identidad.application.dto.ConfiguracionDeApp;
import mx.rutaluvianos.identidad.application.dto.ContextoDeSegundoPaso;
import mx.rutaluvianos.identidad.application.port.entrada.ConfigurarSegundoPaso;
import mx.rutaluvianos.identidad.application.port.salida.CifradorDeSecretos;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeSecretosDeSegundoPaso;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigosDeRecuperacion;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSegundoPaso;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaDelSegundoPaso;
import mx.rutaluvianos.identidad.application.soporte.CodigosDeSegundoPasoPorCorreo;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.domain.error.DemasiadosEnvios;
import mx.rutaluvianos.identidad.domain.error.ErrorDominio;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoNoConfigurado;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoYaConfigurado;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.estado.MetodoDeSegundoPaso;
import mx.rutaluvianos.identidad.domain.modelo.CodigoDeRecuperacion;
import mx.rutaluvianos.identidad.domain.modelo.SegundoPaso;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.Base32;
import mx.rutaluvianos.identidad.domain.politica.PoliticaDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.politica.SegundoPasoObligatorio;
import mx.rutaluvianos.identidad.domain.valor.CodigoDeRecuperacionId;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Configurar el segundo paso con el acceso intermedio (docs/83 S4, S5, S16, S19, S20).
 *
 * <p><strong>Regla central:</strong> con el segundo paso ya <em>activo</em> no se puede volver a
 * configurar con solo la contraseña ({@link SegundoPasoYaConfigurado}). Si se pudiera, quien robe la
 * contraseña registraría su propia app y entraría. Mientras está <em>pendiente</em> se puede empezar de
 * nuevo (se reemplaza el secreto y los códigos).</p>
 *
 * <p>El secreto y los 8 códigos en claro solo existen dentro de {@link ConfiguracionDeApp}, que se
 * entrega una vez: a la base van el secreto <strong>cifrado</strong> y el <strong>hash</strong> de cada
 * código. Cada paso queda en auditoría en la misma transacción (decisión 254).</p>
 */
public final class ServicioConfigurarSegundoPaso implements ConfigurarSegundoPaso {

    private final boolean habilitado;
    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final RepositorioSegundoPaso segundoPasos;
    private final RepositorioCodigosDeRecuperacion recuperacion;
    private final CifradorDeSecretos cifrador;
    private final GeneradorDeSecretosDeSegundoPaso generador;
    private final ServicioHash servicioHash;
    private final CodigosDeSegundoPasoPorCorreo codigosPorCorreo;
    private final OperacionAuditada auditada;
    private final Reloj reloj;
    private final PoliticaDelSegundoPaso politica;
    private final String emisorTotp;

    public ServicioConfigurarSegundoPaso(boolean habilitado,
            RepositorioUsuarios usuarios,
            RepositorioRoles roles,
            RepositorioSegundoPaso segundoPasos,
            RepositorioCodigosDeRecuperacion recuperacion,
            CifradorDeSecretos cifrador,
            GeneradorDeSecretosDeSegundoPaso generador,
            ServicioHash servicioHash,
            CodigosDeSegundoPasoPorCorreo codigosPorCorreo,
            OperacionAuditada auditada,
            Reloj reloj,
            PoliticaDelSegundoPaso politica,
            String emisorTotp) {
        this.habilitado = habilitado;
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.segundoPasos = Objects.requireNonNull(segundoPasos, "El repositorio es obligatorio");
        this.recuperacion = Objects.requireNonNull(recuperacion,
                "El repositorio de códigos de recuperación es obligatorio");
        this.cifrador = Objects.requireNonNull(cifrador, "El cifrador es obligatorio");
        this.generador = Objects.requireNonNull(generador, "El generador es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.codigosPorCorreo = Objects.requireNonNull(codigosPorCorreo,
                "Los códigos por correo son obligatorios");
        this.auditada = Objects.requireNonNull(auditada, "La operación auditada es obligatoria");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.politica = Objects.requireNonNull(politica, "La política es obligatoria");
        this.emisorTotp = Objects.requireNonNull(emisorTotp, "El nombre para la app es obligatorio");
    }

    @Override
    public ConfiguracionDeApp configurarApp(ContextoDeSegundoPaso contexto) {
        Objects.requireNonNull(contexto, "El contexto es obligatorio");
        Instant ahora = reloj.ahora();
        return auditada.ejecutar(
                () -> iniciarApp(contexto, ahora),
                creada -> AuditoriaDelSegundoPaso.ok(AuditoriaDelSegundoPaso.APP_INICIADA,
                        contexto.usuarioId(), ahora, contexto.ip(), contexto.userAgent(),
                        Map.of("metodo", MetodoDeSegundoPaso.APP.codigo())),
                rechazo -> rechazada(AuditoriaDelSegundoPaso.APP_INICIADA, contexto, ahora, rechazo));
    }

    @Override
    public CodigoEnviado elegirCorreo(ContextoDeSegundoPaso contexto) {
        Objects.requireNonNull(contexto, "El contexto es obligatorio");
        Instant ahora = reloj.ahora();
        Pendiente pendiente = auditada.ejecutar(
                () -> iniciarCorreo(contexto, ahora),
                creado -> AuditoriaDelSegundoPaso.ok(AuditoriaDelSegundoPaso.CORREO_ELEGIDO,
                        contexto.usuarioId(), ahora, contexto.ip(), contexto.userAgent(),
                        Map.of("metodo", MetodoDeSegundoPaso.CORREO.codigo())),
                rechazo -> rechazada(AuditoriaDelSegundoPaso.CORREO_ELEGIDO, contexto, ahora, rechazo));
        // Fuera de la transacción: un correo no se deshace.
        codigosPorCorreo.enviar(pendiente.destino(), pendiente.codigo());
        return new CodigoEnviado(true, CanalEnvio.CORREO);
    }

    @Override
    public CodigoEnviado reenviarCodigoPorCorreo(ContextoDeSegundoPaso contexto) {
        Objects.requireNonNull(contexto, "El contexto es obligatorio");
        Instant ahora = reloj.ahora();
        // S20: sin cuenta que pueda hacer esto, se responde igual que con envío real y no se manda nada.
        Optional<Usuario> elegible = cuentaElegible(contexto.usuarioId(), ahora);
        if (elegible.isEmpty()) {
            return new CodigoEnviado(true, CanalEnvio.CORREO);
        }
        Usuario usuario = elegible.orElseThrow();
        String codigo = auditada.ejecutar(
                () -> reenviar(usuario, ahora),
                creado -> AuditoriaDelSegundoPaso.ok(AuditoriaDelSegundoPaso.CODIGO_ENVIADO,
                        usuario.id(), ahora, contexto.ip(), contexto.userAgent(),
                        Map.of("metodo", MetodoDeSegundoPaso.CORREO.codigo())),
                rechazo -> rechazada(AuditoriaDelSegundoPaso.CODIGO_ENVIADO, contexto, ahora, rechazo));
        codigosPorCorreo.enviar(usuario.correo(), codigo);
        return new CodigoEnviado(true, CanalEnvio.CORREO);
    }

    // ------------------------------------------------------------------
    // Dentro de la transacción de la operación auditada
    // ------------------------------------------------------------------

    private ConfiguracionDeApp iniciarApp(ContextoDeSegundoPaso contexto, Instant ahora) {
        Usuario usuario = cuentaElegible(contexto.usuarioId(), ahora).orElseThrow(SesionInvalida::new);
        Optional<SegundoPaso> actual = exigirQuePuedaConfigurar(usuario.id(), ahora);

        byte[] secreto = generador.nuevoSecretoDeApp();
        SegundoPaso nuevo = SegundoPaso.iniciarApp(usuario.id(),
                cifrador.cifrar(secreto, usuario.id().toString()), ahora);
        actual.ifPresent(nuevo::conservarContadoresDe);
        segundoPasos.guardar(nuevo);

        List<String> enClaro = new ArrayList<>();
        List<CodigoDeRecuperacion> hashes = new ArrayList<>();
        for (int i = 0; i < politica.codigosDeRecuperacion(); i++) {
            String codigo = generador.nuevoCodigoDeRecuperacion();
            enClaro.add(codigo);
            hashes.add(CodigoDeRecuperacion.nuevo(CodigoDeRecuperacionId.generar(), usuario.id(),
                    servicioHash.hash(CodigoDeRecuperacion.normalizar(codigo)), ahora));
        }
        recuperacion.reemplazarTodos(usuario.id(), hashes);

        String base32 = Base32.codificar(secreto);
        return new ConfiguracionDeApp(base32, enlaceOtpauth(base32, usuario), enClaro);
    }

    private Pendiente iniciarCorreo(ContextoDeSegundoPaso contexto, Instant ahora) {
        Usuario usuario = cuentaElegible(contexto.usuarioId(), ahora).orElseThrow(SesionInvalida::new);
        Optional<SegundoPaso> actual = exigirQuePuedaConfigurar(usuario.id(), ahora);
        exigirQuePasoLaEspera(usuario.id(), ahora);

        SegundoPaso nuevo = SegundoPaso.iniciarCorreo(usuario.id(), ahora);
        actual.ifPresent(nuevo::conservarContadoresDe);
        segundoPasos.guardar(nuevo);
        // Si antes había una app pendiente, sus códigos de recuperación ya no sirven de nada.
        recuperacion.reemplazarTodos(usuario.id(), List.of());
        return new Pendiente(usuario.correo(), codigosPorCorreo.crear(usuario.id(), ahora));
    }

    private String reenviar(Usuario usuario, Instant ahora) {
        SegundoPaso segundoPaso = segundoPasos.buscarDe(usuario.id())
                .filter(guardado -> guardado.metodo() == MetodoDeSegundoPaso.CORREO)
                .orElseThrow(SegundoPasoNoConfigurado::new);
        segundoPaso.exigirNoBloqueado(ahora);
        exigirQuePasoLaEspera(usuario.id(), ahora);
        return codigosPorCorreo.crear(usuario.id(), ahora);
    }

    /** Bloqueado o ya activo: no se configura. Devuelve lo que hubiera pendiente para reemplazarlo. */
    private Optional<SegundoPaso> exigirQuePuedaConfigurar(UsuarioId usuarioId, Instant ahora) {
        Optional<SegundoPaso> actual = segundoPasos.buscarDe(usuarioId);
        actual.ifPresent(guardado -> {
            guardado.exigirNoBloqueado(ahora);
            if (guardado.estaActivo()) {
                throw new SegundoPasoYaConfigurado();
            }
        });
        return actual;
    }

    /** S19 y docs/54 §6.9.3: ni antes de 60 s ni más allá del tope por hora o por día. */
    private void exigirQuePasoLaEspera(UsuarioId usuarioId, Instant ahora) {
        codigosPorCorreo.exigirQuePuedaEnviar(usuarioId, ahora);
    }

    // ------------------------------------------------------------------
    // Ayudas
    // ------------------------------------------------------------------

    /** La cuenta existe, puede entrar y su rol exige segundo paso (y el segundo paso está habilitado). */
    private Optional<Usuario> cuentaElegible(UsuarioId usuarioId, Instant ahora) {
        if (!habilitado) {
            return Optional.empty();
        }
        Optional<Usuario> encontrado = usuarios.buscarPorId(usuarioId);
        if (encontrado.isEmpty()) {
            return Optional.empty();
        }
        Usuario usuario = encontrado.orElseThrow();
        if (!usuario.puedeEntrar()
                || !SegundoPasoObligatorio.aplicaA(roles.vigentesDe(usuarioId, ahora), ahora)) {
            return Optional.empty();
        }
        return encontrado;
    }

    private static EventoDeAuditoria rechazada(String accion,
            ContextoDeSegundoPaso contexto, Instant ahora, ErrorDominio rechazo) {
        return AuditoriaDelSegundoPaso.negado(accion, contexto.usuarioId(), ahora, contexto.ip(),
                contexto.userAgent(), Map.of("motivo", rechazo.getClass().getSimpleName()));
    }

    /** Lo que sale de la transacción de «elegir correo»: a quién y qué código mandar después. */
    private record Pendiente(Correo destino, String codigo) {

        @Override
        public String toString() {
            return "Pendiente[código oculto]";
        }
    }

    /** El enlace {@code otpauth://} que las apps leen del QR (con el nombre del servicio como emisor). */
    private String enlaceOtpauth(String secretoBase32, Usuario usuario) {
        String emisor = codificar(emisorTotp);
        String cuenta = codificar(usuario.correo().valor());
        return "otpauth://totp/%s:%s?secret=%s&issuer=%s&algorithm=SHA1&digits=%d&period=%d"
                .formatted(emisor, cuenta, secretoBase32, emisor,
                        PoliticaDelSegundoPaso.DIGITOS, politica.pasoTotp().toSeconds());
    }

    private static String codificar(String texto) {
        return URLEncoder.encode(texto, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
