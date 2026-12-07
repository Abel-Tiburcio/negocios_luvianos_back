package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.ResultadoVerificacion;
import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;

/**
 * CU-02: verificar el correo con el codigo de 6 digitos y activar la cuenta si ya estan las dos
 * verificaciones (docs/54 seccion 3).
 *
 * <p><strong>Regla de seguridad:</strong> si el correo no existe se responde el mismo
 * {@link CodigoInvalido} que un codigo equivocado; la pantalla no sirve para descubrir quien esta
 * registrado.</p>
 *
 * <p><strong>Atomicidad (decision 170, docs/56 seccion 11).</strong> Verificar escribe dos cosas:
 * marca el codigo como usado y actualiza el usuario. Las dos van dentro de una sola transaccion,
 * mediante el puerto {@link Transaccion}: si falla el segundo guardado, el codigo <strong>no queda
 * usado</strong> y la persona puede reintentar con el mismo codigo. Los eventos se publican
 * despues del commit (docs/56 seccion 11.1).</p>
 */
public final class VerificarCorreo {

    private final RepositorioUsuarios usuarios;
    private final RepositorioCodigos codigos;
    private final VerificadorDeCodigo verificador;
    private final Reloj reloj;
    private final PublicadorEventos publicador;
    private final Transaccion transaccion;

    public VerificarCorreo(RepositorioUsuarios usuarios,
                           RepositorioCodigos codigos,
                           ServicioHash servicioHash,
                           Reloj reloj,
                           PublicadorEventos publicador,
                           Transaccion transaccion) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.codigos = Objects.requireNonNull(codigos, "El repositorio de códigos es obligatorio");
        this.verificador = new VerificadorDeCodigo(codigos, servicioHash, transaccion);
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.publicador = Objects.requireNonNull(publicador, "El publicador de eventos es obligatorio");
        this.transaccion = Objects.requireNonNull(transaccion, "La transacción es obligatoria");
    }

    public ResultadoVerificacion ejecutar(Correo correo, String codigoEnClaro) {
        Objects.requireNonNull(correo, "El correo es obligatorio");

        // 1. Buscar al usuario; si no existe, el mismo error generico (no revelar). Una cuenta
        //    bloqueada o dada de baja no verifica nada (403): lo decide el agregado.
        Usuario usuario = usuarios.buscarPorCorreo(correo).orElseThrow(CodigoInvalido::new);
        usuario.exigirVerificacionPermitida();
        Instant ahora = reloj.ahora();

        // 2 a 4. Codigo vigente: se valida; si es correcto vuelve ya marcado como usado, pero sin
        // guardar todavia. Un intento fallido ya quedo contado y confirmado aqui dentro.
        CodigoAcceso codigo = verificador.validar(
                usuario.id(), TipoCodigo.VERIFICAR_CORREO, codigoEnClaro, ahora);

        // 5 a 7. Una sola transaccion: codigo usado + usuario verificado (y activado si ya estaban
        // las dos). Si el guardado del usuario falla, el codigo no queda quemado.
        EstadoUsuario estado = transaccion.ejecutar(() -> {
            codigos.guardar(codigo);
            usuario.verificarCorreo(ahora);
            VerificadorDeCodigo.activarSiCorresponde(usuario, ahora);
            usuarios.guardar(usuario);
            return usuario.estado();
        });

        // Los eventos se publican solo con el dato ya confirmado (docs/56 seccion 11.1).
        publicador.publicar(usuario.tomarEventos());

        return new ResultadoVerificacion(usuario.id(), estado);
    }
}
