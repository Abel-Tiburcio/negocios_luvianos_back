package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.ResultadoVerificacion;
import mx.rutaluvianos.identidad.application.port.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.Reloj;
import mx.rutaluvianos.identidad.application.port.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.ServicioHash;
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
 */
public final class ConfirmarTelefono {

    private final RepositorioUsuarios usuarios;
    private final VerificadorDeCodigo verificador;
    private final Reloj reloj;
    private final PublicadorEventos publicador;

    public ConfirmarTelefono(RepositorioUsuarios usuarios,
                             RepositorioCodigos codigos,
                             ServicioHash servicioHash,
                             Reloj reloj,
                             PublicadorEventos publicador) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.verificador = new VerificadorDeCodigo(codigos, servicioHash);
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.publicador = Objects.requireNonNull(publicador, "El publicador de eventos es obligatorio");
    }

    public ResultadoVerificacion ejecutar(Telefono telefono, String codigoEnClaro) {
        Objects.requireNonNull(telefono, "El teléfono es obligatorio");

        // 1. Buscar al usuario; si no existe, el mismo error generico (no revelar).
        Usuario usuario = usuarios.buscarPorTelefono(telefono).orElseThrow(CodigoInvalido::new);
        Instant ahora = reloj.ahora();

        // 2 a 4. Codigo vigente de tipo VERIFICAR_TELEFONO: validar y marcar usado.
        verificador.validar(usuario.id(), TipoCodigo.VERIFICAR_TELEFONO, codigoEnClaro, ahora);

        // 5 y 6. Confirmar y activar si ya estan las dos.
        usuario.confirmarTelefono(ahora);
        VerificadorDeCodigo.activarSiCorresponde(usuario, ahora);

        // 7. Guardar y publicar despues de guardar.
        usuarios.guardar(usuario);
        publicador.publicar(usuario.tomarEventos());

        return new ResultadoVerificacion(usuario.id(), usuario.estado());
    }
}
