package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;

/**
 * Apoyo compartido por CU-02 y CU-03: busca el codigo vigente, lo valida y guarda su resultado.
 *
 * <p>No es un caso de uso: no tiene {@code ejecutar}. Existe para que verificar correo y confirmar
 * telefono no repitan las mismas cuatro lineas (docs/54 seccion 3).</p>
 *
 * <p><strong>Atomicidad y contador de intentos (decision 170, docs/56 seccion 11).</strong> La
 * validacion correcta marca el codigo como usado <em>en memoria</em> y lo devuelve al caso de uso,
 * que lo guarda dentro de la <strong>misma</strong> transaccion que el usuario: si el segundo
 * guardado falla, el codigo no queda usado.</p>
 *
 * <p>Un intento fallido es lo contrario: el error de negocio hace revertir la transaccion de la
 * verificacion, asi que el contador se guarda <strong>antes</strong> de lanzar, en su propia
 * transaccion ya confirmada. Si se guardara dentro del bloque que revierte, cinco tiros de fuerza
 * bruta nunca agotarian el codigo.</p>
 */
final class VerificadorDeCodigo {

    private final RepositorioCodigos codigos;
    private final ServicioHash servicioHash;
    private final Transaccion transaccion;

    VerificadorDeCodigo(RepositorioCodigos codigos, ServicioHash servicioHash,
            Transaccion transaccion) {
        this.codigos = Objects.requireNonNull(codigos, "El repositorio de códigos es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.transaccion = Objects.requireNonNull(transaccion, "La transacción es obligatoria");
    }

    /**
     * Valida el codigo en claro contra el vigente de ese usuario y tipo.
     *
     * <p>Si el hash no coincide, el intento ya quedo sumado en el agregado y se guarda de verdad
     * antes de propagar el error: si no, la fuerza bruta nunca se agota (docs/54 seccion 6.4).</p>
     *
     * <p>Si el codigo es correcto, se devuelve <strong>ya marcado como usado</strong> pero
     * <strong>sin guardar</strong>: el caso de uso lo persiste junto con el usuario dentro de la
     * transaccion. Guardarlo aqui abriria una transaccion distinta y un fallo posterior dejaria el
     * codigo quemado sin la verificacion hecha.</p>
     */
    CodigoAcceso validar(UsuarioId usuarioId, TipoCodigo tipo, String codigoEnClaro, Instant ahora) {
        CodigoAcceso codigo = codigos.buscarVigente(usuarioId, tipo)
                .orElseThrow(CodigoInvalido::new);
        String recibido = codigoEnClaro == null ? "" : codigoEnClaro;
        try {
            // La comparacion la hace el puerto (Argon2id usa una sal distinta por codigo, asi que
            // recalcular el hash y comparar cadenas nunca coincidiria). El dominio solo decide.
            codigo.validarCon(servicioHash.coincide(recibido, codigo.hash()), ahora);
        } catch (RuntimeException error) {
            // Transaccion propia, ya confirmada: el intento fallido no se puede perder aunque la
            // verificacion que lo provoco termine en error.
            transaccion.ejecutar(() -> {
                codigos.guardar(codigo);
                return null;
            });
            throw error;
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
