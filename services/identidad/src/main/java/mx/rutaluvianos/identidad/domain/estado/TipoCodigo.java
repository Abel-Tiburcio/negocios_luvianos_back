package mx.rutaluvianos.identidad.domain.estado;

import java.time.Duration;

/**
 * Para que sirve un codigo de acceso y cuanto vive (docs/54 seccion 6.3).
 *
 * <p>La vigencia va pegada al tipo para que no exista un codigo sin fecha de vencimiento
 * calculable: el agregado {@link CodigoAcceso} la usa al crearlo. Los intentos maximos son
 * los mismos (5) para todos los tipos.</p>
 */
public enum TipoCodigo {

    /** Entrar sin contrasena (docs/10 seccion 1 ter). */
    LOGIN(Duration.ofMinutes(10)),

    /** Verificar el correo al registrarse (docs/10 seccion 1 bis, docs/39 seccion 4.2). */
    VERIFICAR_CORREO(Duration.ofHours(24)),

    /** Confirmar el telefono por SMS (docs/39 seccion 4.2). */
    VERIFICAR_TELEFONO(Duration.ofMinutes(10)),

    /** Recuperar la contrasena (docs/39 seccion 4.2). */
    RECUPERAR(Duration.ofMinutes(30)),

    /** Codigo del dueno para que el admin vea datos sensibles (docs/43 seccion 5). */
    AUTORIZAR_ACCESO(Duration.ofMinutes(15));

    private final Duration vigencia;

    TipoCodigo(Duration vigencia) {
        this.vigencia = vigencia;
    }

    /** Tiempo que el codigo sirve desde que se creo. */
    public Duration vigencia() {
        return vigencia;
    }
}
