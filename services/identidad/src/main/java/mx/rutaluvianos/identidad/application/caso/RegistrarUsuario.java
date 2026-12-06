package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.SolicitudRegistro;
import mx.rutaluvianos.identidad.application.dto.UsuarioCreado;
import mx.rutaluvianos.identidad.application.port.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.GeneradorCodigo;
import mx.rutaluvianos.identidad.application.port.GeneradorId;
import mx.rutaluvianos.identidad.application.port.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.Reloj;
import mx.rutaluvianos.identidad.application.port.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.ServicioHash;
import mx.rutaluvianos.identidad.domain.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.CodigoId;
import mx.rutaluvianos.identidad.domain.Contrasena;
import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.NombrePersona;
import mx.rutaluvianos.identidad.domain.Telefono;
import mx.rutaluvianos.identidad.domain.TipoCodigo;
import mx.rutaluvianos.identidad.domain.Usuario;
import mx.rutaluvianos.identidad.domain.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.CorreoYaRegistrado;
import mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado;

/**
 * CU-01: crear la cuenta y mandar el codigo de verificacion del correo (docs/54 seccion 3).
 *
 * <p>Coordina; las reglas las pone el dominio ({@link Usuario}, objetos de valor). No lee el reloj
 * del sistema ni habla con la base: todo pasa por puertos.</p>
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

    public RegistrarUsuario(RepositorioUsuarios usuarios,
                            RepositorioCodigos codigos,
                            ServicioHash servicioHash,
                            EnviadorCodigo enviador,
                            Reloj reloj,
                            GeneradorId generadorId,
                            GeneradorCodigo generadorCodigo,
                            PublicadorEventos publicador) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.codigos = Objects.requireNonNull(codigos, "El repositorio de códigos es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.enviador = Objects.requireNonNull(enviador, "El enviador de códigos es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.generadorId = Objects.requireNonNull(generadorId, "El generador de id es obligatorio");
        this.generadorCodigo = Objects.requireNonNull(generadorCodigo,
                "El generador de códigos es obligatorio");
        this.publicador = Objects.requireNonNull(publicador, "El publicador de eventos es obligatorio");
    }

    public UsuarioCreado ejecutar(SolicitudRegistro solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de registro es obligatoria");

        // 1. Objetos de valor: si algo viene mal, el dominio se detiene aqui.
        NombrePersona nombre = new NombrePersona(solicitud.nombre(), solicitud.apellidos());
        Correo correo = new Correo(solicitud.correo());
        Telefono telefono = new Telefono(solicitud.telefono());
        Contrasena contrasena = new Contrasena(solicitud.contrasena());

        // 2 y 3. Nadie se registra dos veces con el mismo correo o telefono.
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
        // usuario, asi que insertarlo primero viola la restriccion en PostgreSQL. Ademas deja
        // la cuenta creada aunque el envio del correo falle (paso 9).
        usuarios.guardar(usuario);

        // 8. Codigo de verificacion del correo (24 h) guardado, sin el codigo en claro.
        String codigoEnClaro = crearCodigoDeCorreo(id, ahora);

        // 9. El codigo en claro solo viaja al enviador; nunca se persiste.
        enviador.enviarPorCorreo(correo, codigoEnClaro);

        // 10. Eventos despues de guardar (outbox): nunca se avisa de algo que no paso.
        publicador.publicar(usuario.tomarEventos());

        return new UsuarioCreado(id, usuario.estado(), correo, nombre, telefono);
    }

    /** Paso 7: invalida los codigos anteriores de ese tipo y guarda el nuevo. */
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
}
