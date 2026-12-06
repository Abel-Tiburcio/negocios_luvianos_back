package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.port.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.ServicioHash;
import mx.rutaluvianos.identidad.domain.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.TipoCodigo;
import mx.rutaluvianos.identidad.domain.Usuario;
import mx.rutaluvianos.identidad.domain.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;

/**
 * Apoyo compartido por CU-02 y CU-03: busca el codigo vigente, lo valida y guarda su resultado.
 *
 * <p>No es un caso de uso: no tiene {@code ejecutar}. Existe para que verificar correo y confirmar
 * telefono no repitan las mismas cuatro lineas (docs/54 seccion 3).</p>
 */
final class VerificadorDeCodigo {

    private final RepositorioCodigos codigos;
    private final ServicioHash servicioHash;

    VerificadorDeCodigo(RepositorioCodigos codigos, ServicioHash servicioHash) {
        this.codigos = Objects.requireNonNull(codigos, "El repositorio de códigos es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
    }

    /**
     * Valida el codigo en claro contra el vigente de ese usuario y tipo.
     *
     * <p>El codigo se guarda <strong>siempre</strong>, aunque la validacion falle: si el hash no
     * coincide, el intento ya quedo sumado y hay que persistirlo o la fuerza bruta nunca se agota
     * (docs/54 seccion 6.4).</p>
     */
    CodigoAcceso validar(UsuarioId usuarioId, TipoCodigo tipo, String codigoEnClaro, Instant ahora) {
        CodigoAcceso codigo = codigos.buscarVigente(usuarioId, tipo)
                .orElseThrow(CodigoInvalido::new);
        String recibido = codigoEnClaro == null ? "" : codigoEnClaro;
        try {
            codigo.validar(servicioHash.hash(recibido), ahora);
        } finally {
            codigos.guardar(codigo);
        }
        return codigo;
    }

    /** Paso 6 de CU-02: el agregado decide; aqui solo se pregunta si ya estan las dos. */
    static void activarSiCorresponde(Usuario usuario, Instant ahora) {
        if (usuario.estaCorreoVerificado() && usuario.estaTelefonoConfirmado()) {
            usuario.activar(ahora);
        }
    }
}
