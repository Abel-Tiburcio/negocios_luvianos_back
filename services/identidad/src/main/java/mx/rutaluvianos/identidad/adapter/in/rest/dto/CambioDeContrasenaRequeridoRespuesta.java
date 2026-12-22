package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import java.time.Instant;

/**
 * Respuesta de {@code POST /v1/sesiones} cuando la contraseña es la temporal y está vigente (docs/85 T1).
 *
 * <p>No es una sesión: {@code tokenIntermedio} solo sirve en {@code POST /v1/sesiones/cambio-contrasena},
 * una vez y durante 10 minutos. No trae {@code token} ni {@code tokenDeRefresco}, así que la app no puede
 * confundirlo con un acceso. El token no se imprime en {@link #toString()}.</p>
 */
public record CambioDeContrasenaRequeridoRespuesta(
        boolean requiereCambioDeContrasena,
        String tokenIntermedio,
        Instant expiraEn) {

    @Override
    public String toString() {
        return "CambioDeContrasenaRequeridoRespuesta[requiereCambioDeContrasena=%s, expiraEn=%s, token oculto]"
                .formatted(requiereCambioDeContrasena, expiraEn);
    }
}
