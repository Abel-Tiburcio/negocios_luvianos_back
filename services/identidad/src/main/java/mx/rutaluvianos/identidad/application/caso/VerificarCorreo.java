package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.ResultadoVerificacion;
import mx.rutaluvianos.identidad.application.port.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.Reloj;
import mx.rutaluvianos.identidad.application.port.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.ServicioHash;
import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.TipoCodigo;
import mx.rutaluvianos.identidad.domain.Usuario;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;

/**
 * CU-02: verificar el correo con el codigo de 6 digitos y activar la cuenta si ya estan las dos
 * verificaciones (docs/54 seccion 3).
 *
 * <p><strong>Regla de seguridad:</strong> si el correo no existe se responde el mismo
 * {@link CodigoInvalido} que un codigo equivocado; la pantalla no sirve para descubrir quien esta
 * registrado.</p>
 */
public final class VerificarCorreo {

    private final RepositorioUsuarios usuarios;
    private final VerificadorDeCodigo verificador;
    private final Reloj reloj;
    private final PublicadorEventos publicador;

    public VerificarCorreo(RepositorioUsuarios usuarios,
                           RepositorioCodigos codigos,
                           ServicioHash servicioHash,
                           Reloj reloj,
                           PublicadorEventos publicador) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.verificador = new VerificadorDeCodigo(codigos, servicioHash);
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.publicador = Objects.requireNonNull(publicador, "El publicador de eventos es obligatorio");
    }

    public ResultadoVerificacion ejecutar(Correo correo, String codigoEnClaro) {
        Objects.requireNonNull(correo, "El correo es obligatorio");

        // 1. Buscar al usuario; si no existe, el mismo error generico (no revelar).
        Usuario usuario = usuarios.buscarPorCorreo(correo).orElseThrow(CodigoInvalido::new);
        Instant ahora = reloj.ahora();

        // 2 a 4. Buscar el codigo vigente, validarlo y marcarlo usado.
        verificador.validar(usuario.id(), TipoCodigo.VERIFICAR_CORREO, codigoEnClaro, ahora);

        // 5 y 6. El agregado verifica y decide si ya puede activarse.
        usuario.verificarCorreo(ahora);
        VerificadorDeCodigo.activarSiCorresponde(usuario, ahora);

        // 7. Guardar y publicar despues de guardar.
        usuarios.guardar(usuario);
        publicador.publicar(usuario.tomarEventos());

        return new ResultadoVerificacion(usuario.id(), usuario.estado());
    }
}
