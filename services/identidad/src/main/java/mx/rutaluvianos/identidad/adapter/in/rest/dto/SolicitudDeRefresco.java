package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /v1/sesiones/refrescar} (docs/71 §2.2).
 *
 * <p>El refresco es opaco y viaja en claro solo en esta peticion. Un cuerpo vacio o sin el campo
 * es <strong>400 PETICION_INVALIDA</strong> (lo resuelve la validacion del borde antes de llegar al
 * caso de uso); un refresco con formato pero desconocido es 401, porque eso ya lo decide el caso de
 * uso mirando la base.</p>
 *
 * <p>{@link #toString()} oculta el token: un log con un refresco es una sesion regalada (H-01).</p>
 */
public record SolicitudDeRefresco(
        @NotBlank(message = "Falta el token de refresco")
        @Size(max = 200, message = "El token de refresco es demasiado largo")
        String tokenDeRefresco) {

    /** El token en claro nunca se imprime (docs/50 §14, H-01). */
    @Override
    public String toString() {
        return "SolicitudDeRefresco[tokenDeRefresco oculto]";
    }
}
