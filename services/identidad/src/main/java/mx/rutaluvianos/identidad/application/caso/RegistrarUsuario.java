package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.SolicitudRegistro;
import mx.rutaluvianos.identidad.application.dto.UsuarioCreado;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorId;
import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.valor.CodigoId;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.CorreoYaRegistrado;
import mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado;

/**
 * CU-01: crear la cuenta y mandar el codigo de verificacion del correo (docs/54 seccion 3).
 *
 * <p>Coordina; las reglas las pone el dominio ({@link Usuario}, objetos de valor). No lee el reloj
 * del sistema ni habla con la base: todo pasa por puertos.</p>
 *
 * <p><strong>Atomicidad (decision 167, docs/56 seccion 11).</strong> Registrar escribe dos filas
 * (la cuenta y su codigo). Las dos van dentro de una sola transaccion, mediante el puerto
 * {@link Transaccion}: o quedan las dos, o no queda ninguna. Antes cada {@code guardar} abria su
 * propia transaccion; si el segundo fallaba, la cuenta quedaba {@code PENDIENTE} sin codigo, el
 * cliente recibia un 500 y al reintentar un 409 sin poder activarla nunca.</p>
 *
 * <p><strong>El envio del correo queda fuera de la transaccion, a proposito.</strong> Un correo
 * no se puede deshacer: si se enviara dentro y la transaccion revirtiera despues, la persona
 * habria recibido un codigo de una cuenta que no existe. Al reves es aceptable: si el correo
 * falla, la cuenta y el codigo ya estan confirmados y la persona puede pedir otro codigo. Por eso
 * el orden es (1) dentro: validar, guardar la cuenta y guardar el codigo; (2) fuera: enviar.</p>
 */
public final class RegistrarUsuario {

    private final RepositorioUsuarios usuarios;
    private final RepositorioCodigos codigos;
    private final ServicioHash servicioHash;
    private final EnviadorCodigo enviador;
    private final Reloj reloj;
    private final GeneradorId generadorId;
    private final GeneradorCodigo generadorCodigo;
    private final PublicadorEventos publicador;
    private final Transaccion transaccion;

    public RegistrarUsuario(RepositorioUsuarios usuarios,
                            RepositorioCodigos codigos,
                            ServicioHash servicioHash,
                            EnviadorCodigo enviador,
                            Reloj reloj,
                            GeneradorId generadorId,
                            GeneradorCodigo generadorCodigo,
                            PublicadorEventos publicador,
                            Transaccion transaccion) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.codigos = Objects.requireNonNull(codigos, "El repositorio de códigos es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.enviador = Objects.requireNonNull(enviador, "El enviador de códigos es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.generadorId = Objects.requireNonNull(generadorId, "El generador de id es obligatorio");
        this.generadorCodigo = Objects.requireNonNull(generadorCodigo,
                "El generador de códigos es obligatorio");
        this.publicador = Objects.requireNonNull(publicador, "El publicador de eventos es obligatorio");
        this.transaccion = Objects.requireNonNull(transaccion, "La transacción es obligatoria");
    }

    public UsuarioCreado ejecutar(SolicitudRegistro solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de registro es obligatoria");

        // (1) Dentro de la transaccion: validar, guardar la cuenta y guardar su codigo.
        // Si cualquiera de los dos guardados falla, no queda ninguno de los dos.
        Registro registro = transaccion.ejecutar(() -> guardarCuentaYCodigo(solicitud));

        // (2) Fuera de la transaccion, con las filas ya confirmadas: primero se avisa a la
        // persona y despues se publican los eventos. Ni el correo ni los eventos entran en la
        // transaccion porque no se pueden revertir (y porque hasta hoy el publicador es un
        // pendiente del outbox que no escribe nada).
        enviador.enviarPorCorreo(registro.usuario().correo(), registro.codigoEnClaro());
        publicador.publicar(registro.usuario().tomarEventos());

        Usuario usuario = registro.usuario();
        return new UsuarioCreado(usuario.id(), usuario.estado(), usuario.correo(),
                usuario.nombre(), usuario.telefono());
    }

    /**
     * El bloque atomico: todo lo que toca la base. Devuelve el codigo en claro para que el
     * llamador lo envie <strong>despues</strong> del commit; aqui nunca se envia nada.
     */
    private Registro guardarCuentaYCodigo(SolicitudRegistro solicitud) {
        // 1. Objetos de valor: si algo viene mal, el dominio se detiene aqui.
        NombrePersona nombre = new NombrePersona(solicitud.nombre(), solicitud.apellidos());
        Correo correo = new Correo(solicitud.correo());
        Telefono telefono = new Telefono(solicitud.telefono());
        Contrasena contrasena = new Contrasena(solicitud.contrasena());

        // 2 y 3. Nadie se registra dos veces con el mismo correo o telefono. Se comprueba dentro
        // de la transaccion: la restriccion unica de la base sigue siendo la red de seguridad.
        if (usuarios.existeCorreo(correo)) {
            throw new CorreoYaRegistrado("Si ese correo está registrado, te enviamos un mensaje");
        }
        if (usuarios.existeTelefono(telefono)) {
            throw new TelefonoYaRegistrado("Ese teléfono ya tiene una cuenta");
        }

        // 4 y 5. El hash lo produce infraestructura; el id lo genera la aplicacion.
        String contrasenaHash = servicioHash.hash(solicitud.contrasena());
        UsuarioId id = generadorId.generar();
        Instant ahora = reloj.ahora();

        // 6. Nace PENDIENTE y emite UsuarioRegistrado.
        Usuario usuario = Usuario.registrar(id, nombre, correo, telefono, contrasena,
                contrasenaHash, solicitud.fechaNacimiento(), solicitud.aceptaMarketing(), ahora);

        // 7. Se guarda la cuenta antes de crear su codigo: el codigo tiene una llave foranea a
        // usuario, asi que insertarlo primero viola la restriccion en PostgreSQL.
        usuarios.guardar(usuario);

        // 8. Codigo de verificacion del correo (24 h) guardado, sin el codigo en claro.
        String codigoEnClaro = crearCodigoDeCorreo(id, ahora);

        return new Registro(usuario, codigoEnClaro);
    }

    /** Paso 8: invalida los codigos anteriores de ese tipo y guarda el nuevo. */
    private String crearCodigoDeCorreo(UsuarioId usuarioId, Instant ahora) {
        codigos.invalidarAnteriores(usuarioId, TipoCodigo.VERIFICAR_CORREO, ahora);
        String codigoEnClaro = generadorCodigo.generar();
        codigos.guardar(CodigoAcceso.generar(
                CodigoId.generar(),
                usuarioId,
                TipoCodigo.VERIFICAR_CORREO,
                servicioHash.hash(codigoEnClaro),
                ahora));
        return codigoEnClaro;
    }

    /** Lo que sale del bloque atomico: la cuenta ya guardada y el codigo que hay que enviar. */
    private record Registro(Usuario usuario, String codigoEnClaro) {
    }
}
