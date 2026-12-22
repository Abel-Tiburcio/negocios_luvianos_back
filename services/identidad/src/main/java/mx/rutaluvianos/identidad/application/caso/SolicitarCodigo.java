package mx.rutaluvianos.identidad.application.caso;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.CanalEnvio;
import mx.rutaluvianos.identidad.application.dto.CodigoEnviado;
import mx.rutaluvianos.identidad.application.dto.SolicitudCodigo;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.valor.CodigoId;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.politica.LimiteDeEnvios;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;
import mx.rutaluvianos.identidad.domain.error.DemasiadosEnvios;
import mx.rutaluvianos.identidad.domain.error.TelefonoInvalido;

/**
 * Manda un codigo nuevo cuando la persona lo pide (docs/54 seccion 6.9, decision 134 = B).
 *
 * <p>Un solo caso de uso para los cinco reenvios: confirmar el telefono (SMS), repetir el correo,
 * entrar sin contrasena y recuperar la contrasena. El tipo decide que codigo se crea y el canal lo
 * decide el tipo (docs/54 seccion 6.9.2).</p>
 *
 * <p><strong>No revela quien esta registrado:</strong> una cuenta inexistente, un dato ilegible,
 * una cuenta dada de baja, una cuenta <strong>bloqueada</strong> y una cuenta que <strong>agoto su
 * cuota</strong> reciben la misma respuesta que un envio real; salvo en el envio real, no se manda
 * ni se guarda nada. Esa respuesta sale de una sola funcion ({@link #respuesta(CanalEnvio)}) y no lleva
 * ningun dato de la cuenta: ni contadores, ni fechas, ni tiempos (docs/54 secciones 6.9.8 y
 * 6.9.9, decision 136 = A).</p>
 *
 * <p>La neutralidad es estricta: bloqueada y cuota agotada <strong>no lanzan error</strong> por
 * este endpoint sin sesion, porque el error tambien delataria que la cuenta existe. Quien esta
 * bloqueado se entera al entrar con su contrasena ({@code IniciarSesion} responde
 * {@code CuentaBloqueada}, docs/55 seccion 5); quien agoto la cuota, al reintentar mas tarde. Lo
 * unico que sigue lanzando {@code CodigoInvalido} es un {@code tipo} nulo o
 * {@code AUTORIZAR_ACCESO}: eso es un error de quien llama, no informacion de la cuenta.</p>
 *
 * <p>Coordina; las reglas las ponen el dominio ({@link LimiteDeEnvios}, {@link CodigoAcceso}) y los
 * objetos de valor. No lee el reloj del sistema ni habla con la base: todo pasa por puertos.</p>
 *
 * <p><strong>Atomicidad (decisión 167, docs/56 §11).</strong> Pedir un código escribe dos veces:
 * invalida los anteriores y guarda el nuevo. Las dos escrituras van dentro de una sola
 * transacción, mediante el puerto {@link Transaccion}: si el guardado del nuevo falla, los
 * anteriores <strong>siguen sirviendo</strong>. Antes, cada escritura abría su propia transacción
 * y un fallo en la segunda dejaba a la persona sin el código viejo y sin el nuevo.</p>
 *
 * <p><strong>El envío queda fuera de la transacción, a propósito</strong> (igual que el correo del
 * registro): un SMS o un correo no se pueden deshacer. Se envía cuando el código ya está
 * confirmado; si el envío falla, el código existe y se puede pedir otro.</p>
 */
public final class SolicitarCodigo {

    private final RepositorioUsuarios usuarios;
    private final RepositorioCodigos codigos;
    private final ServicioHash servicioHash;
    private final EnviadorCodigo enviador;
    private final Reloj reloj;
    private final GeneradorCodigo generadorCodigo;
    private final Transaccion transaccion;

    public SolicitarCodigo(RepositorioUsuarios usuarios,
                           RepositorioCodigos codigos,
                           ServicioHash servicioHash,
                           EnviadorCodigo enviador,
                           Reloj reloj,
                           GeneradorCodigo generadorCodigo,
                           Transaccion transaccion) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.codigos = Objects.requireNonNull(codigos, "El repositorio de códigos es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.enviador = Objects.requireNonNull(enviador, "El enviador de códigos es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.generadorCodigo = Objects.requireNonNull(generadorCodigo,
                "El generador de códigos es obligatorio");
        this.transaccion = Objects.requireNonNull(transaccion, "La transacción es obligatoria");
    }

    public CodigoEnviado ejecutar(SolicitudCodigo solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de código es obligatoria");
        TipoCodigo tipo = tipoQueSePuedePedir(solicitud.tipo());
        CanalEnvio canal = canalDe(tipo);
        Instant ahora = reloj.ahora();

        // 1 y 2. Sin cuenta, de baja, bloqueada o con un dato ilegible: misma respuesta, nada mas.
        // La regla del estado vive en el dominio (decision 141): aqui solo se pregunta.
        Optional<Usuario> encontrado = buscar(solicitud.identificador());
        if (encontrado.isEmpty()) {
            return respuesta(canal);
        }
        Usuario usuario = encontrado.orElseThrow();
        if (!usuario.puedeRecibirCodigo()) {
            return respuesta(canal);
        }

        // 3. El limite es regla de negocio: lo decide la politica del dominio. Si la cuota esta
        // agotada se responde neutro, sin enviar ni guardar: el error delataria que la cuenta
        // existe (docs/54 seccion 6.9.9). El contador se sigue calculando para no saltarse la regla.
        int enLaUltimaHora = enviadosDesde(usuario.id(), tipo, ahora, LimiteDeEnvios.VENTANA_POR_HORA);
        int enLasUltimas24h = enviadosDesde(usuario.id(), tipo, ahora, LimiteDeEnvios.VENTANA_POR_DIA);
        try {
            LimiteDeEnvios.puedeEnviar(enLaUltimaHora, enLasUltimas24h);
        } catch (DemasiadosEnvios cuotaAgotada) {
            return respuesta(canal);
        }

        // 4 a 6. Dentro de una sola transacción: los códigos viejos dejan de servir y se guarda
        // el nuevo, ya hasheado. Si el guardado falla, la invalidación se revierte con él: la
        // persona conserva el código que ya tenía.
        String codigoEnClaro = transaccion.ejecutar(
                () -> crearYGuardar(usuario.id(), tipo, ahora));

        // 7. Fuera de la transacción, con el código ya confirmado: el código en claro solo viaja
        // al enviador y nunca se persiste.
        enviar(canal, usuario, codigoEnClaro);

        return respuesta(canal);
    }

    /**
     * Solo los cuatro tipos de la seccion 6.9.2. El codigo del dueno ({@code AUTORIZAR_ACCESO})
     * tiene su propio camino con segundo factor (docs/43 seccion 5): no se pide por aqui.
     */
    private static TipoCodigo tipoQueSePuedePedir(TipoCodigo tipo) {
        // SEGUNDO_PASO tiene su propio camino, atado al acceso intermedio (docs/83 S18): pedirlo por
        // aqui, sin haber probado la contrasena, mandaria codigos del admin a su correo a cualquiera.
        if (tipo == null || tipo == TipoCodigo.AUTORIZAR_ACCESO || tipo == TipoCodigo.SEGUNDO_PASO) {
            throw new CodigoInvalido();
        }
        return tipo;
    }

    /** El canal lo decide el tipo (docs/54 seccion 6.9.2): el telefono va por SMS, el resto por correo. */
    private static CanalEnvio canalDe(TipoCodigo tipo) {
        return tipo == TipoCodigo.VERIFICAR_TELEFONO ? CanalEnvio.SMS : CanalEnvio.CORREO;
    }

    /**
     * Busca a la persona por el identificador que escribio: con arroba es correo, si no telefono.
     *
     * <p>Un texto que no puede ser ni correo ni telefono se trata como cuenta inexistente, para
     * responder igual que si existiera: el formato no debe delatar nada.</p>
     */
    private Optional<Usuario> buscar(String identificador) {
        String limpio = identificador == null ? "" : identificador.trim();
        if (limpio.isEmpty()) {
            return Optional.empty();
        }
        try {
            if (limpio.contains("@")) {
                return usuarios.buscarPorCorreo(new Correo(limpio));
            }
            return usuarios.buscarPorTelefono(new Telefono(limpio));
        } catch (CorreoInvalido | TelefonoInvalido datoIlegible) {
            return Optional.empty();
        }
    }

    /** Cuantos codigos de ese tipo salieron en la ventana que termina en {@code ahora}. */
    private int enviadosDesde(UsuarioId usuarioId, TipoCodigo tipo, Instant ahora, Duration ventana) {
        return codigos.contarEnviados(usuarioId, tipo, ahora.minus(ventana));
    }

    /**
     * Pasos 4 a 6, <strong>dentro de la transacción</strong>: invalida los anteriores, genera el
     * código y guarda solo su hash. Nunca se envía nada aquí: un envío no se puede revertir.
     */
    private String crearYGuardar(UsuarioId usuarioId, TipoCodigo tipo, Instant ahora) {
        codigos.invalidarAnteriores(usuarioId, tipo, ahora);
        String codigoEnClaro = generadorCodigo.generar();
        codigos.guardar(CodigoAcceso.generar(
                CodigoId.generar(),
                usuarioId,
                tipo,
                servicioHash.hash(codigoEnClaro),
                ahora));
        return codigoEnClaro;
    }

    /** Paso 7: el destino sale del usuario, no del texto que se escribio. */
    private void enviar(CanalEnvio canal, Usuario usuario, String codigoEnClaro) {
        if (canal == CanalEnvio.SMS) {
            enviador.enviarPorSms(usuario.telefono(), codigoEnClaro);
        } else {
            enviador.enviarPorCorreo(usuario.correo(), codigoEnClaro);
        }
    }

    /**
     * La unica respuesta de este endpoint (docs/54 secciones 6.9.8 y 6.9.9, decision 136 = A):
     * identica para un envio real, una cuenta inexistente, un dato ilegible, una cuenta dada de
     * baja, una bloqueada y una que agoto su cuota.
     *
     * <p>No recibe ni lee nada de la cuenta a proposito. Si aqui se agregara un dato suyo —cuantos
     * codigos quedan, cuando se mando el ultimo, un "ya te enviamos uno"—, una cuenta con envios
     * previos responderia distinto que un correo inexistente y se podria averiguar quien existe.</p>
     */
    private static CodigoEnviado respuesta(CanalEnvio canal) {
        return new CodigoEnviado(true, canal);
    }
}
