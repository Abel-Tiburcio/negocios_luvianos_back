package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.ResultadoVerificacion;
import mx.rutaluvianos.identidad.application.port.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.Reloj;
import mx.rutaluvianos.identidad.application.port.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.ServicioHash;
import mx.rutaluvianos.identidad.application.port.Transaccion;
import mx.rutaluvianos.identidad.domain.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.Telefono;
import mx.rutaluvianos.identidad.domain.TipoCodigo;
import mx.rutaluvianos.identidad.domain.Usuario;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;

/**
 * CU-03: confirmar el telefono con el codigo que llego por SMS y activar la cuenta si ya estan las
 * dos verificaciones (docs/54 seccion 3).
 *
 * <p>Es el mismo camino que CU-02; solo cambia el tipo de codigo y el metodo del agregado. Si el
 * SMS no esta contratado, el adaptador de {@code EnviadorCodigo} manda el codigo por correo y este
 * caso de uso no cambia (docs/07).</p>
 *
 * <p><strong>Atomicidad (decision 170, docs/56 seccion 11).</strong> Igual que CU-02: marcar el
 * codigo como usado y actualizar el usuario van en una sola transaccion. Si el guardado del
 * usuario falla, el codigo no queda usado y se puede reintentar.</p>
 */
public final class ConfirmarTelefono {

    private final RepositorioUsuarios usuarios;
    private final RepositorioCodigos codigos;
    private final VerificadorDeCodigo verificador;
    private final Reloj reloj;
    private final PublicadorEventos publicador;
    private final Transaccion transaccion;

    public ConfirmarTelefono(RepositorioUsuarios usuarios,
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

    public ResultadoVerificacion ejecutar(Telefono telefono, String codigoEnClaro) {
        Objects.requireNonNull(telefono, "El teléfono es obligatorio");

        // 1. Buscar al usuario; si no existe, el mismo error generico (no revelar). Bloqueada o de
        //    baja no verifica nada (403).
        Usuario usuario = usuarios.buscarPorTelefono(telefono).orElseThrow(CodigoInvalido::new);
        usuario.exigirVerificacionPermitida();
        Instant ahora = reloj.ahora();

        // 2 a 4. Codigo vigente de tipo VERIFICAR_TELEFONO: validar; si es correcto vuelve marcado
        // como usado, sin guardar. El intento fallido ya quedo contado y confirmado.
        CodigoAcceso codigo = verificador.validar(
                usuario.id(), TipoCodigo.VERIFICAR_TELEFONO, codigoEnClaro, ahora);

        // 5 a 7. Codigo usado + usuario confirmado (y activado si ya estaban las dos), todo o nada.
        EstadoUsuario estado = transaccion.ejecutar(() -> {
            codigos.guardar(codigo);
            usuario.confirmarTelefono(ahora);
            VerificadorDeCodigo.activarSiCorresponde(usuario, ahora);
            usuarios.guardar(usuario);
            return usuario.estado();
        });

        publicador.publicar(usuario.tomarEventos());

        return new ResultadoVerificacion(usuario.id(), estado);
    }
}
