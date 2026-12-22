package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /v1/sesiones/segundo-paso/verificacion}: <strong>o</strong> {@code codigo}
 * (6 dígitos de la app, o el del correo) <strong>o</strong> {@code codigoDeRecuperacion}. Que venga
 * exactamente uno lo decide el caso de uso; aquí solo se acota el tamaño. Si este objeto acaba en un
 * log, no imprime los códigos.
 */
public record SolicitudDeSegundoPasoRest(
        @Size(max = 16, message = "El código es demasiado largo")
        String codigo,

        @Size(max = 32, message = "El código de recuperación es demasiado largo")
        String codigoDeRecuperacion) {

    @Override
    public String toString() {
        return "SolicitudDeSegundoPasoRest[códigos ocultos]";
    }
}
